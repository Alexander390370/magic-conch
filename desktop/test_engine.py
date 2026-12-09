import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from conch_engine import ConchEngine

e = ConchEngine()
res = {}


def done(ans, err):
    res["a"] = ans
    res["e"] = err


for q in ["明天会下雨吗？", "我什么时候能发财？", "为什么我总是睡不着？"]:
    t0 = time.time()
    e.ask(q, on_done=done)
    while "a" not in res:
        time.sleep(0.2)
    answer = res["a"]
    err = res["e"]
    print(f"Q: {q}")
    print(f"A: {answer[:300]}")
    print(f"   耗时 {time.time() - t0:.1f}s  错误={err}")
    print()
    res.clear()
