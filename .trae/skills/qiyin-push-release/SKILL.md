---
name: qiyin-push-release
description: 栖音（qiyin）项目的提交、推送与发布流程。当用户要求提交、推送、打标签或发布本项目时使用。强制规则：推送必须打版本标签且不发 GitHub Release；推送前构建 release APK，APK 不上传不提交；版本号用 0.0.0 三段式、满十进一。
---

# 栖音推送与发布流程

## 仓库信息
- 远程：`origin` -> `https://github.com/sideonkeibulllll/qiyin-.git`
- 主分支：`main`

## 版本号规则
- 格式：`大版本.中版本.小更新`（`0.0.0`），标签带 `v` 前缀，如 `v0.1.0`
- 满十进一：`0.0.9 -> 0.1.0`，`0.9.9 -> 1.0.0`
- 标签版本必须与 `app/build.gradle` 的 `versionName` 一致，`versionCode` 每次递增

## 硬性规则
1. 每次推送必须打标签，只推标签，不创建 GitHub Release（不要执行 `gh release create`）
2. 每次推送前必须构建 release APK：`.\gradlew.bat assembleRelease`
3. APK 不上传：不提交、不推送、不作为 Release 资产（`*.apk` 已在 `.gitignore` 中）
4. 提交信息用中文，说明本次改动

## 操作步骤
1. 修改 `app/build.gradle`：更新 `versionName` 与 `versionCode`
2. 构建 release：`.\gradlew.bat assembleRelease`，确认产物生成在 `app/build/outputs/apk/release/` 下，仅保留在本地
3. 检查改动：`git status`、`git diff --stat`，确认没有误提交 build 产物或 `local.properties`
4. 提交：`git add -A` 后 `git commit -m "<中文说明>"`
5. 打标签：`git tag v<versionName>`
6. 推送代码与标签：`git push origin main`，再 `git push origin v<versionName>`
7. 汇报：版本号、标签名、提交哈希、APK 本地路径（不上传）

## 实测经验（2026-12-28，v0.1.1 首发跑通）

### 环境
- 本机 JDK 21 可直接跑 AGP 8.12.3，不用另装 JDK 17
- Gradle wrapper（8.14.3，腾讯镜像）随仓库提交；`local.properties` 不入库，新机需手写 `sdk.dir=C\:\\Users\\tianming\\AppData\\Local\\Android\\Sdk`
- 依赖：Compose BOM 2025.10.01 · Media3 1.11.2 · Room 2.8.5（KSP `2.2.20-2.0.4`，必须和 Kotlin 2.2.20 配对）

### 构建与装机
- Debug：`.\gradlew.bat :app:assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`
- Release：`.\gradlew.bat assembleRelease` → `app/build/outputs/apk/release/app-release.apk`
- release 已配 `signingConfig signingConfigs.debug`，产物可直接装机；要正式签名再换 keystore
- 装机：`adb -s <serial> install -r <apk 路径>`
- 若 `adb install` 报 `Failure [-99]` 或 `No UID for ... in user 0`：去手机 开发者选项 打开「USB 安装」再试；还不行就让主人手动装
- 设备：`7dd683dd`（OPPO / ColorOS，Android 16，1080×2400），adb 截屏 `adb -s 7dd683dd exec-out screencap -p > shot.png`

### 版本记录
- v0.1.0（abbe66d）：初始化项目，M1 扫/列/放
- v0.1.1：图标 + 搬迁改移动（带 awa 跳过）+ M2 后台/通知栏/队列

### 注意
- 调试截图 `.tmp_*.png`、临时解包的 `.tmp_*` 目录提交前删干净
- 推 tag 前先 `git ls-remote --tags origin` 确认没重名，重名就顺延小版本
