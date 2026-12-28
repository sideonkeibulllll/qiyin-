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
