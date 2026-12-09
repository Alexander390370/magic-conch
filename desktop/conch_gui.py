#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""神奇海螺 · 电脑版界面（tkinter）"""

import queue
import tkinter as tk
from tkinter import scrolledtext, messagebox, ttk

from conch_engine import ConchEngine, random_opener

# ───────────────────────── 配色 ─────────────────────────
SEA = "#1E88A8"
DEEP = "#0D3B4C"
SHELL = "#F7C6C0"
SAND = "#FFF8EC"
WHITE = "#FFFFFF"
HOT = "#D84315"
GREY = "#888888"

SAMPLES = ["明天会下雨吗？", "我什么时候能发财？", "宇宙的尽头是什么？", "中午吃什么好？"]


class ConchApp:
    def __init__(self, root: tk.Tk):
        self.root = root
        self.busy = False
        self.msg_queue: queue.Queue = queue.Queue()

        root.title("神奇海螺")
        root.geometry("720x820")
        root.minsize(520, 600)
        root.configure(bg=SAND)

        try:
            self.engine = ConchEngine()
        except FileNotFoundError as e:
            messagebox.showerror("启动失败", str(e))
            root.destroy()
            return

        self._build()
        self._pump()
        self._append_system("问海螺一个问题。它什么都知道，但什么都不对。")

    # ───────────── 界面搭建 ─────────────

    def _build(self):
        # 顶栏
        top = tk.Frame(self.root, bg=SHELL, height=64)
        top.pack(fill=tk.X)
        top.pack_propagate(False)

        tk.Label(top, text="🐚 神奇海螺", bg=SHELL, fg=DEEP,
                 font=("MicrosoftYaHei", 17, "bold")).pack(side=tk.LEFT, padx=18)

        self.mode_var = tk.StringVar(value="疯癫")
        self.mode_btn = tk.Button(
            top, textvariable=self.mode_var, bg=WHITE, fg=HOT,
            font=("MicrosoftYaHei", 10), relief=tk.FLAT,
            padx=12, pady=4, cursor="hand2", command=self._toggle_mode,
        )
        self.mode_btn.pack(side=tk.RIGHT, padx=(0, 8), pady=14)

        tk.Button(top, text="清空", bg=WHITE, fg=DEEP,
                  font=("MicrosoftYaHei", 10), relief=tk.FLAT,
                  padx=12, pady=4, cursor="hand2",
                  command=self._clear).pack(side=tk.RIGHT, pady=14)

        # 对话区
        wrap = tk.Frame(self.root, bg=SAND)
        wrap.pack(fill=tk.BOTH, expand=True, padx=18, pady=(14, 8))

        self.chat = scrolledtext.ScrolledText(
            wrap, bg=SAND, fg=DEEP, wrap=tk.WORD, relief=tk.FLAT,
            font=("MicrosoftYaHei", 11), padx=10, pady=10,
            state=tk.DISABLED, cursor="arrow",
        )
        self.chat.pack(fill=tk.BOTH, expand=True)

        # 文本标签样式
        self.chat.tag_config("q", foreground=WHITE, background=SEA,
                             lmargin1=120, lmargin2=120, rmargin=10,
                             font=("MicrosoftYaHei", 11), spacing1=6, spacing3=6)
        self.chat.tag_config("a", foreground=DEEP, background=WHITE,
                             lmargin1=10, lmargin2=10, rmargin=120,
                             font=("MicrosoftYaHei", 11), spacing1=6, spacing3=6)
        self.chat.tag_config("sys", foreground=GREY, justify=tk.CENTER,
                             font=("MicrosoftYaHei", 9), spacing1=4, spacing3=10)
        self.chat.tag_config("err", foreground="#B71C1C",
                             font=("MicrosoftYaHei", 10), spacing1=4, spacing3=10)

        # 示例问题
        sample_bar = tk.Frame(self.root, bg=SAND)
        sample_bar.pack(fill=tk.X, padx=18)
        for s in SAMPLES:
            tk.Button(sample_bar, text=s, bg=WHITE, fg=SEA,
                      font=("MicrosoftYaHei", 9), relief=tk.FLAT,
                      padx=10, pady=3, cursor="hand2",
                      command=lambda q=s: self._ask(q)).pack(side=tk.LEFT, padx=(0, 6), pady=4)

        # 输入栏
        bottom = tk.Frame(self.root, bg=SHELL)
        bottom.pack(fill=tk.X, side=tk.BOTTOM)

        self.entry = tk.Text(bottom, height=2, bg=WHITE, fg=DEEP,
                             font=("MicrosoftYaHei", 11), relief=tk.FLAT,
                             padx=12, pady=8, wrap=tk.WORD)
        self.entry.pack(side=tk.LEFT, fill=tk.BOTH, expand=True, padx=(14, 8), pady=12)
        self.entry.bind("<Return>", self._on_return)
        self.entry.bind("<Shift-Return>", lambda e: None)

        self.send_btn = tk.Button(bottom, text="提问", bg=SEA, fg=WHITE,
                                  font=("MicrosoftYaHei", 12, "bold"),
                                  relief=tk.FLAT, padx=20, cursor="hand2",
                                  command=self._send)
        self.send_btn.pack(side=tk.RIGHT, padx=(0, 14), pady=12)

        # 状态栏
        self.status = tk.Label(self.root, text="就绪", bg=SAND, fg=GREY,
                               font=("MicrosoftYaHei", 9), anchor=tk.W)
        self.status.pack(fill=tk.X, padx=18, pady=(0, 6))

        self.entry.focus_set()

    # ───────────── 交互 ─────────────

    def _on_return(self, _event):
        self._send()
        return "break"  # 阻止 Text 插入换行

    def _send(self):
        q = self.entry.get("1.0", tk.END).strip()
        if q:
            self._ask(q)

    def _ask(self, question: str):
        if self.busy:
            return
        q = question.strip()
        if not q:
            return

        self.busy = True
        self.entry.delete("1.0", tk.END)
        self.send_btn.config(state=tk.DISABLED, bg=GREY)
        self.status.config(text="海螺正在转动……")
        self._append("q", f"  {q}  ")
        self._append("sys", random_opener())

        self.engine.ask(q, on_done=self._on_answer)

    def _on_answer(self, answer: str, error: str | None):
        """在引擎线程里被调用，转交给主线程处理。"""
        self.msg_queue.put((answer, error))

    def _pump(self):
        """轮询结果队列，保证 UI 更新都在主线程。"""
        try:
            while True:
                answer, error = self.msg_queue.get_nowait()
                self._show_result(answer, error)
        except queue.Empty:
            pass
        self.root.after(80, self._pump)

    def _show_result(self, answer: str, error: str | None):
        if error:
            self._append("err", error)
        else:
            self._append("a", f"  {answer}  ")
        self.busy = False
        self.send_btn.config(state=tk.NORMAL, bg=SEA)
        self.status.config(text="就绪")
        self.entry.focus_set()

    def _toggle_mode(self):
        self.engine.chaos = not self.engine.chaos
        self.mode_var.set("疯癫" if self.engine.chaos else "正常")
        self.mode_btn.config(fg=HOT if self.engine.chaos else DEEP)
        self._append_system("已切到「疯癫」模式，海螺更敢编了"
                            if self.engine.chaos else "已切到「正常」模式，海螺稍微收敛")

    def _clear(self):
        self.engine.clear()
        self.chat.config(state=tk.NORMAL)
        self.chat.delete("1.0", tk.END)
        self.chat.config(state=tk.DISABLED)
        self._append_system("海螺把刚才的事都忘了。")

    # ───────────── 文本输出 ─────────────

    def _append(self, tag: str, text: str):
        self.chat.config(state=tk.NORMAL)
        self.chat.insert(tk.END, text + "\n", tag)
        self.chat.see(tk.END)
        self.chat.config(state=tk.DISABLED)

    def _append_system(self, text: str):
        self._append("sys", text)


def main():
    root = tk.Tk()
    # 让 emoji 能显示
    try:
        root.option_add("*Font", "MicrosoftYaHei 10")
    except tk.TclError:
        pass
    ConchApp(root)
    root.mainloop()


if __name__ == "__main__":
    main()
