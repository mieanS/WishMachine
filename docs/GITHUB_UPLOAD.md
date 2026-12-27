# 首次上传到 GitHub 与发布 v1.0

本文以 GitHub 用户 `mieanS`、仓库名 `WishMachine` 为例。如果你创建仓库时使用了其他名称，请替换命令中的 `WishMachine`。

进入目录的命令请按终端类型选择；后续 Git 命令在 Git Bash、PowerShell 和 CMD 中相同。本文只提供操作步骤，不会自动提交或上传文件。

## 一、在 GitHub 创建空仓库

1. 登录 GitHub，点击右上角 **＋ → New repository**。
2. Repository name 填写 `WishMachine`。
3. 建议将 Visibility 设为 **Public**。
4. 不要勾选 **Add a README file**，因为本地已经有 README。
5. 不要从网页添加 `.gitignore` 或 `license`，避免首次推送产生不必要的合并。
6. 点击 **Create repository**。

如果已经通过网页创建了带 README 的仓库，先不要执行下面的首次推送命令，也不要使用强制推送；应先处理远端已有提交。

## 二、打开本地项目目录

项目实际位置是：

```text
D:\KimiData\kimi\Workspaces\Focus App
```

请根据你当前使用的终端，选择下面**其中一种**写法，不要混用。

### PowerShell

```powershell
Set-Location "D:\KimiData\kimi\Workspaces\Focus App"
Get-Location
```

### CMD（命令提示符）

```bat
cd /d "D:\KimiData\kimi\Workspaces\Focus App"
cd
```

### Git Bash

```bash
cd "/d/KimiData/kimi/Workspaces/Focus App"
pwd
pwd -W
```

成功后应进入 `D:\KimiData\kimi\Workspaces\Focus App`。Git Bash 的 `pwd` 会显示为 `/d/KimiData/kimi/Workspaces/Focus App`，这是同一目录的正常显示方式。

## 三、初始化 Git，并设置本仓库提交身份

```bash
git init
git config user.name "mieanS"
git config user.email "gemyst@163.com"
```

这里没有使用 `--global`，不会修改其他项目的 Git 提交身份。

## 四、暂存文件并检查上传范围

```bash
git add .
git --no-pager status
git --no-pager ls-files
```

`--no-pager` 可避免 Git 打开分页查看器。若在其他 Git 命令后看到左下角 `(END)`，表示内容已经显示到末尾，按 `q` 键即可回到命令提示符，不会修改任何文件。

首次上传时，`git ls-files` 会列出已经暂存、准备提交的文件。`git status` 用于查看当前状态，这两个命令足够完成上传前检查。

重点确认暂存列表中**没有**以下内容：

- `.toolchain/`、`.gradle/`、`.kotlin/`、`.android-build/`。
- `deliverables/`、`tools/` 和任何 `build/`。
- `local.properties`、`key.properties`。
- `*.apk`、`*.aab`、`*.jks`、`*.keystore`。

可以检查本机目录是否确实被忽略：

```bash
git check-ignore -v .toolchain/ .android-build/ .gradle/ .kotlin/ deliverables/ tools/
```

命令列出这些路径，表示对应的 `.gitignore` 规则已生效。

如果误暂存了不该上传的文件，可以只取消暂存，不删除本地文件：

```bash
git restore --staged -- "文件路径"
```

## 五、创建首次提交

```bash
git commit -m "feat: 发布许愿机 1.0"
git branch -M main
```

## 六、连接 GitHub 仓库并推送

```bash
git remote add origin "https://github.com/mieanS/WishMachine.git"
git remote -v
git push -u origin main
```

如果仓库名称不是 `WishMachine`，请先修改远端地址：

```bash
git remote set-url origin "https://github.com/mieanS/你的仓库名.git"
```

推送时按提示完成 GitHub 登录。GitHub 的 HTTPS Git 操作不接受普通登录密码作为凭据，可以使用浏览器授权、Git Credential Manager 或个人访问令牌。**不要把访问令牌写进命令、文档或仓库文件，也不要使用 `git push --force`。**

## 七、创建并推送 v1.0 标签

首次推送成功后执行：

```bash
git tag -a v1.0 -m "许愿机 v1.0"
git push origin v1.0
```

## 八、在 GitHub 创建 Release

1. 打开仓库右侧或顶部的 **Releases**。
2. 点击 **Draft a new release**。
3. 在 **Choose a tag** 中选择刚推送的 `v1.0`。
4. Release title 填写：

   ```text
   许愿机 v1.0｜首个公开测试版
   ```

5. 将 [v1.0 发布说明](releases/v1.0.md) 的内容复制到描述框。
6. 在 **Attach binaries** 区域上传本地文件：

   ```text
   deliverables/WishMachine-v1.0.apk
   ```

7. 当前是测试签名版，且尚未完成真机验证，建议勾选 **This is a pre-release**。
8. 点击 **Publish release**。

发布后，仓库访客即可从 Releases 页面阅读说明并下载 APK，APK 不需要提交到 Git 源码历史中。

## 九、发布后检查

- 仓库首页能够正确显示中文 README。
- Releases 页面存在 `v1.0` 标签和 `WishMachine-v1.0.apk` 附件。
- APK 下载后的 SHA-256 与发布说明一致。
- 仓库中搜索不到签名密钥、访问令牌或本机 SDK 路径。
- Issues 已开启，方便用户反馈问题。
