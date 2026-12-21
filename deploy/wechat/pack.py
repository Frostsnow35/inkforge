#!/usr/bin/env python3
"""生成微信云托管上传 zip，强制 POSIX 正斜杠路径（Docker 构建要求）。

排除：node_modules、target、.git、.workbuddy、密钥文件、.env、已有 zip、暂存目录。
用法：python deploy/wechat/pack.py
"""
import os
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "inkforge-wxcloud-upload.zip"

EXCLUDE_DIRS = {"node_modules", "target", ".git", ".workbuddy", ".wx-staging", "logs", "dist"}
EXCLUDE_FILES = {".master-key.local", ".env", "inkforge-wxcloud-upload.zip"}
EXCLUDE_SUFFIX = {".key", ".zip", ".log", ".tmp"}

count = 0
with zipfile.ZipFile(OUT, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as zf:
    for dirpath, dirnames, filenames in os.walk(ROOT):
        dirnames[:] = [d for d in dirnames if d not in EXCLUDE_DIRS]
        rel_dir = Path(dirpath).relative_to(ROOT)
        for name in filenames:
            if name in EXCLUDE_FILES or Path(name).suffix in EXCLUDE_SUFFIX:
                continue
            full = Path(dirpath) / name
            rel = rel_dir / name
            posix = rel.as_posix()  # 关键：强制正斜杠
            zf.write(full, posix)
            count += 1

print(f"打包完成：{OUT}")
print(f"文件数：{count}，大小：{OUT.stat().st_size / 1024 / 1024:.2f} MB")
