import re, sys, pathlib

root = pathlib.Path(r"C:\Users\Pupil\WorkBuddy\2026-09-26-22-35-35\VodApp\app\src\main\java\com\youqu\vods")
issues = []

for f in sorted(root.rglob("*.kt")):
    src = f.read_text(encoding="utf-8")
    # 1) 括号配平
    for a, b in [("{", "}"), ("(", ")"), ("[", "]")]:
        if src.count(a) != src.count(b):
            issues.append(f"{f.name}: {a}{b} 不配平 {src.count(a)}/{src.count(b)}")
    # 2) TODO / 占位残留
    if re.search(r"\bTODO\b|FIXME|占位", src):
        issues.append(f"{f.name}: 含 TODO/占位残留")
    # 3) import 了大写标识符但未使用 / 使用了未 import 的常见符号
    imports = set(re.findall(r"^import\s+([\w.]+)", src, re.M))
    for imp in imports:
        last = imp.split(".")[-1]
        if last == "*" or last.islower():
            continue
        if not re.search(r"\b" + re.escape(last) + r"\b", src.replace(f"import {imp}", "")):
            issues.append(f"{f.name}: 疑似未使用的 import {imp}")
    # 4) 记录顶层包名
print("FILES:", len(list(root.rglob("*.kt"))))
if issues:
    print("ISSUES:")
    for i in issues:
        print(" -", i)
else:
    print("NO ISSUES")
