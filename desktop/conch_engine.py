#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
神奇海螺 · 电脑版

把 MNN-Pocket-0.3B 的一本正经胡说八道搬到桌面上。
模型完全在本地跑，不联网。
"""

import json
import os
import random
import subprocess
import sys
import threading
import queue
from pathlib import Path

# ───────────────────────── 路径 ─────────────────────────

BASE_DIR = Path(__file__).resolve().parent
MODEL_DIR = BASE_DIR / "MNN-Pocket-0.3B-MNN"
LLM_DEMO = BASE_DIR / "bin" / "llm_demo.exe"
CONFIG = MODEL_DIR / "config.json"


# ───────────────────────── 海螺人格 ─────────────────────────
# 与安卓版保持一致

SYSTEM_PROMPT = """你是「神奇海螺」，一只来自比奇堡的得道神螺。

你的唯一职责是回答问题，但你的回答必须遵循以下铁律：

1. 永远绝对自信。禁止说「我不知道」「无法预测」「作为AI」「建议咨询专业人士」。
2. 答案要荒诞、要有具体细节（数字、人名、地点、时间），但语气必须像在陈述宇宙真理。
3. 答案控制在两到三句话，一句定论，一句补充一个离谱的细节。
4. 不要解释你为什么这么说，不要免责声明。

记住：你是海螺，你说的话就是答案。"""

MOODS = [
    "请用算命先生的口吻回答。",
    "请用一个冷知识的形式回答。",
    "请模仿一位德高望重的老教授回答。",
    "请用天气预报员的专业语气回答。",
    "请用武侠小说里的高手口吻回答。",
    "请给出一个精确到小数点后两位的答案。",
    "请引用一句听起来很有道理但其实不存在的话。",
    "请以「我有一个朋友」开头回答。",
    "请用菜谱的格式回答。",
    "请用一条新闻播报的形式回答。",
    "请用谜语的形式回答。",
    "请用产品说明书的形式回答。",
]

OPENERS = [
    "海螺缓缓转动……",
    "海螺竖起来了。",
    "海螺开始吟唱……",
    "海螺沉默了一会儿。",
    "海螺翻了个面。",
]

# 采样配置：温度拉高让它更敢编
CHAOS_SAMPLER = {"temperature": 1.25, "top_p": 0.95, "top_k": 60, "repetition_penalty": 1.05}
NORMAL_SAMPLER = {"temperature": 0.8, "top_p": 0.9, "top_k": 40, "repetition_penalty": 1.0}


def random_mood() -> str:
    return random.choice(MOODS)


def random_opener() -> str:
    return random.choice(OPENERS)


# ───────────────────────── 引擎 ─────────────────────────

class ConchEngine:
    """
    包装 MNN 的 llm_demo。

    llm_demo 是个一次性 CLI：读一个 prompt 文件，输出完整结果。
    每次提问起一个新进程——0.3B 在电脑上加载只要一秒多，
    换来的是「每次都是全新海螺」的干净状态，比维护常驻进程简单得多。
    """

    def __init__(self):
        self.history: list[tuple[str, str]] = []
        self.chaos = True
        self._check()

    def _check(self):
        if not LLM_DEMO.exists():
            raise FileNotFoundError(
                f"找不到推理引擎：{LLM_DEMO}\n"
                f"请确认 bin/llm_demo.exe 和 dll 都在。"
            )
        if not CONFIG.exists():
            raise FileNotFoundError(f"找不到模型配置：{CONFIG}")

    def _build_prompt(self, question: str, mood: str) -> str:
        """
        拼出送给 llm_demo 的单行文本。

        两点讲究：
        1. 必须压成一行——llm_demo 的 eval() 按行读 prompt 文件，
           多行会被当成多个独立问题各回答一遍（实测过）。
        2. 不手动套 ChatML——llm_demo 内部调 response(prompt) 时会自己
           apply_chat_template，手动套反而会套两层。系统提示词通过
           config.json 的 system_prompt 字段传。

        不带历史：实测 0.3B 带上两轮历史后就开始复读上一轮的答案，
        答非所问。神奇海螺本来也不需要记得你说过什么。
        """
        return f"{question}\\n\\n（{mood}）"

    def _write_config(self) -> Path:
        """
        把采样参数和系统提示词写进临时 config，llm_demo 从这里读。

        必须写在模型目录里：llm_config.json 里的 llm_model / llm_weight /
        tokenizer_file 都是相对 config 所在目录解析的，放别处会找不到模型。
        """
        cfg = json.loads(CONFIG.read_text(encoding="utf-8"))
        cfg.update(CHAOS_SAMPLER if self.chaos else NORMAL_SAMPLER)
        # 系统提示词走 config 的 system_prompt 字段，llm_demo 内部套模板时会带上
        cfg["system_prompt"] = SYSTEM_PROMPT
        # 电脑上线程给多点
        cfg["thread_num"] = 8
        tmp = MODEL_DIR / ".runtime_config.json"
        tmp.write_text(json.dumps(cfg, ensure_ascii=False, indent=2), encoding="utf-8")
        return tmp

    def ask(self, question: str, on_done=None):
        """
        异步提问。[on_done] 在工作线程里被调用，参数为 (答案, 错误信息)。
        """
        mood = random_mood()
        prompt = self._build_prompt(question, mood)

        prompt_file = BASE_DIR / ".prompt.txt"
        prompt_file.write_text(prompt, encoding="utf-8")
        cfg = self._write_config()

        def worker():
            try:
                result = subprocess.run(
                    [str(LLM_DEMO), str(cfg), str(prompt_file)],
                    capture_output=True,
                    text=True,
                    encoding="utf-8",
                    errors="replace",
                    timeout=180,
                    cwd=str(BASE_DIR),
                )
                answer = self._extract(result.stdout, question)
                if not answer:
                    err = (result.stderr or "").strip()[-500:]
                    on_done("", f"海螺翻了个身，什么也没说。\n{err}")
                    return
                on_done(answer, None)
            except subprocess.TimeoutExpired:
                on_done("", "海螺想太久了，超时。")
            except Exception as e:  # noqa: BLE001
                on_done("", f"海螺卡壳了：{e}")

        threading.Thread(target=worker, daemon=True).start()

    @staticmethod
    def _extract(stdout: str, question: str = "") -> str:
        """
        从 llm_demo 的输出里把答案摘出来。

        实测输出结构：
            config path is ...
            main, 325, cost time: ... ms
            Prepare for tuning opt Begin/End
            prompt file is ...
            <答案正文>
            #################################
            prompt tokens num = ...
            decode speed = ... tok/s
            ##################################

        所以答案夹在 "prompt file is" 那一行之后、第一个 "#####" 之前。
        """
        if not stdout:
            return ""

        # 加载失败时 llm_demo 会输出这些，直接判空让上层报错
        for bad in ("LLM init error", "Cannot read model resource", "Can't open file"):
            if bad in stdout:
                return ""

        text = stdout

        # 从 "prompt file is" 那行之后开始取
        lines = text.splitlines()
        start = None
        for i, line in enumerate(lines):
            if line.startswith("prompt file is"):
                start = i + 1
                break
        if start is not None:
            text = "\n".join(lines[start:])

        # 到统计分隔线为止
        for sep in ("#################################", "##################################"):
            if sep in text:
                text = text.split(sep)[0]

        # 去掉可能残留的结束标记
        for stop in ("<|im_end|>", "<|endoftext|>", "<|im_start|>"):
            if stop in text:
                text = text.split(stop)[0]

        text = text.strip()

        # 0.3B 偶尔会把问题原样复读一遍再回答，去掉开头这段
        if question:
            q = question.strip()
            for _ in range(3):  # 最多剥三层，防止复读多遍
                if text.startswith(q):
                    text = text[len(q):].lstrip(" \n\t*—-：:")
                else:
                    break

        return text.strip()

    def clear(self):
        self.history.clear()
