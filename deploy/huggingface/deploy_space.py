#!/usr/bin/env python
"""在 Hugging Face 上创建并部署墨坊 InkForge 的 Docker Space（内嵌 MySQL）。

用法（需先 hf auth login 完成认证）：
    python deploy/huggingface/deploy_space.py

行为：
  1) 用当前登录账号创建/复用名为 inkforge 的 Docker Space；
  2) 上传仓库内容（根 Dockerfile 与 README 替换为 HF 专用版本）；
  3) 配置 INKFORGE_MASTER_KEY、INKFORGE_DB_PWD 两个 Secret；
  4) 打印 Space 访问地址。
"""
import base64
import os
import secrets

from huggingface_hub import HfApi

SPACE_NAME = "inkforge"
REPO_ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))

IGNORE_PATTERNS = [
    ".git",
    ".git/**",
    ".gitignore",
    ".gitattributes",
    ".idea/**",
    ".vscode/**",
    ".codeartsdoer/**",
    ".dumate/**",
    ".workbuddy/**",
    "**/node_modules/**",
    "**/target/**",
    "**/dist/**",
    "**/*.log",
    "logs/**",
    "*.zip",
    "**/*.zip",
    # 根 Dockerfile / README 先跳过，稍后单独上传 HF 专用版本
    "Dockerfile",
    "README.md",
]


def main() -> None:
    api = HfApi()
    user = api.whoami()["name"]
    repo_id = f"{user}/{SPACE_NAME}"
    print(f"[deploy] 登录账号: {user}")
    print(f"[deploy] Space: {repo_id}")

    api.create_repo(repo_id=repo_id, repo_type="space", space_sdk="docker", exist_ok=True)

    print("[deploy] 上传仓库内容 ...")
    api.upload_folder(
        folder_path=REPO_ROOT,
        repo_id=repo_id,
        repo_type="space",
        ignore_patterns=IGNORE_PATTERNS,
        commit_message="deploy: 墨坊 InkForge（内嵌 MySQL 单容器）",
    )

    # 根 Dockerfile 与 README 替换为 HF 专用版本
    hf_dir = os.path.join(REPO_ROOT, "deploy", "huggingface")
    print("[deploy] 写入 HF 专用 Dockerfile 与 README ...")
    api.upload_file(
        path_or_fileobj=os.path.join(hf_dir, "Dockerfile"),
        path_in_repo="Dockerfile",
        repo_id=repo_id,
        repo_type="space",
        commit_message="deploy: 使用 HF 专用单容器 Dockerfile",
    )
    api.upload_file(
        path_or_fileobj=os.path.join(hf_dir, "README.md"),
        path_in_repo="README.md",
        repo_id=repo_id,
        repo_type="space",
        commit_message="deploy: 写入 Space 展示 README",
    )

    # Secrets
    master_key = os.environ.get("INKFORGE_MASTER_KEY")
    if not master_key:
        master_key = base64.b64encode(secrets.token_bytes(32)).decode()
    db_pwd = os.environ.get("INKFORGE_DB_PWD") or secrets.token_urlsafe(18)

    print("[deploy] 配置 Secrets ...")
    api.add_space_secret(repo_id=repo_id, key="INKFORGE_MASTER_KEY", value=master_key)
    api.add_space_secret(repo_id=repo_id, key="INKFORGE_DB_PWD", value=db_pwd)

    print("=" * 60)
    print(f"[deploy] 完成。Space 地址: https://huggingface.co/spaces/{repo_id}")
    print(f"[deploy] INKFORGE_MASTER_KEY = {master_key}")
    print("[deploy] 请妥善保存上面的主密钥；Space 重建后注入同一值可保留 Provider Key。")
    print("=" * 60)


if __name__ == "__main__":
    main()