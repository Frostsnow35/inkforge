#!/usr/bin/env python3
"""生成 ECS 部署上传包，强制 POSIX 正斜杠路径。
复用 deploy/wechat/.master-key.local 的密钥（若存在），不重新生成。
用法：python deploy/ecs/pack.py
"""
import os
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "inkforge-ecs-upload.zip"

EXCLUDE_DIRS = {"node_modules", "target", ".git", ".workbuddy", ".wx-staging", "logs", "dist"}
EXCLUDE_FILES = {".env", ".master-key.local", "inkforge-ecs-upload.zip", "inkforge-wxcloud-upload.zip"}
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
            posix = (rel_dir / name).as_posix()
            zf.write(full, posix)
            count += 1

print(f"打包完成：{OUT}")
print(f"文件数：{count}，大小：{OUT.stat().st_size / 1024 / 1024:.2f} MB")
