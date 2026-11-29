<!--
SPDX-FileCopyrightText: 2015 - 2024 Rime community

SPDX-License-Identifier: GPL-3.0-or-later
-->

# 喵语（Mneko）

基于 Rime 引擎的 Android 输入法：确认一句话时，句尾补上一个「喵」，并按这句话的情绪追加一个颜文字。

[![License: GPL v3](https://img.shields.io/badge/License-GPL%20v3-blue.svg)](https://www.gnu.org/licenses/gpl-3.0)

[English](README.md) | 简体中文 | [繁體中文](README_tc.md)

## 关于

喵语（Mneko）是一款端侧离线的 Android 输入法。输入、解码与情绪识别全部在本地完成：不申请 `INTERNET` 权限，不接入统计、广告或远程配置，输入内容不会离开设备。

- **完全离线**：无网络权限，无远程配置。
- **情绪颜文字**：内置 12 类情绪模型，按句挑选匹配的颜文字，规则引擎兜底。
- **Rime 内核**：方案、词库与 `.trime.yaml` 主题沿用 Rime 生态。
- **轻量界面**：不新增浮层、提示或状态栏变化。

## 隐私

喵语不申请 `INTERNET` 权限。输入文本、情绪模型与颜文字库都保存在设备本地，不上传任何内容，也不收集使用统计。

## 开发入门

### 准备

#### 开发环境要求

- Android SDK 和 Android NDK
  - 如果还不熟悉 Android 开发，建议安装 [Android Studio](https://developer.android.google.cn/studio)，它会自动安装并配置 Android 开发环境。

- JDK（OpenJDK）17
- Python 3 (用于给 OpenCC 生成词典文本文件）

#### Windows 上的前提条件

当前构建配置会使构建过程中创建符号链接，开发者需要：

- 启用[开发者模式](https://learn.microsoft.com/zh-cn/windows/apps/get-started/enable-your-device-for-development) 以在无管理员权限的情况下创建符号链接。

- 启用 `git` 的符号链接支持：

  ```powershell
  git config --global core.symlinks true
  ```

如果无法或者不想启用上述设置也没关系。构建系统会自动在符号链接创建失败时使用复制代替。

### 构建

#### 1. 克隆此项目并拉取所有子模块。

```sh
git clone https://github.com/vitoriga20/Mneko.git
git submodule update --init --recursive
# 可以使用部分克隆节约时间
git submodule update --init --recursive --filter=blob:none
```

#### 2. 编译调试版本:

```sh
# On Linux or macOS
make debug

# On Windows
.\gradlew assembleDebug
```

#### 3. 编译正式版本：

请创建 `keystore.properties` 文件，包含以下内容，注明[签名信息](https://developer.android.com/studio/publish/app-signing.html)：

```gradle.properties
storePassword=myStorePassword
keyPassword=mykeyPassword
keyAlias=myKeyAlias
storeFile=myStoreFileLocation
```

然后执行：

```sh
# On Linux or macOS
make release

# On Windows
.\gradlew assembleRelease
```

### 故障排除

```
Target "boost_log_setup" links to target "Boost::coroutine" but the target was not found.
```

在 Linux 或 macOS 上执行 `make clean`，Windows 上执行 `.\gradlew clean`。

其他问题:

1. 首先尝试 `make clean`
2. 确保你的仓库与最新版本一致。如果你修改了一个或更多的子模块，请确保它们与当前仓库版本兼容。
3. 如果问题依然存在（不太可能）, 尝试进行一次新的克隆。
4. 检查是否有 PR/issue 与你的问题相关。 如果有的话，尝试他们的解决方案。
5. 如果以上方法都不工作，你可以提一个 issue 来寻求帮助(可选)。

## 实现说明

喵语的输入法内核来自 Trime，并在其提交路径上增加了一层静默后处理：确认一句话时，在句尾追加「喵」，并按本地情绪识别追加一个由 ASCII/标点拼成的颜文字。

- 完全离线：不申请 `INTERNET`，不接入统计、广告或远程配置。
- 零感知 UI：不新增浮层、提示、振动或状态栏变化。
- 不修改 librime/C++、词库与方案 YAML；实现位于 `app/src/main/java/com/osfans/trime/mneko/`。
- 唯一配置源：`app/src/main/assets/mneko/mneko_config.json`（说明见 `docs/config.md`）。
- 情绪细分为 12 类：`happy/cute/love/shy/angry/sad/fear/pain/tired/speechless/surprised/neutral`；8 类粗情绪继续负责阈值。
- 内置情绪模型：纯 Kotlin 字符 2-3 gram TF-IDF + Softmax 回归，权重在 `assets/mneko/emotion/model.json`，模型为主、规则兜底。
- 内置颜文字材料库：`app/src/main/assets/mneko/kaomoji/`（12 类细分类，启动时并入配置精选；清单见 `index.json`）。
- 接入锚点与取舍：`docs/anchor.md`、`docs/decisions.md`；验收记录：`docs/acceptance.md`；模型说明：`materials/emotion_model/README.md`。

本项目以 **GPL-3.0-or-later** 发布（见 `LICENSE`）。

## 鸣谢

- [Trime](https://github.com/osfans/trime) 与 Rime 社区：本项目的输入法架构、构建体系、内置主题与词库均源自该项目，上游贡献者名单保留在 `AUTHORS`。
- [RIME](https://rime.im)、[OpenCC](https://github.com/BYVoid/OpenCC) 以及下文列出的其他开源库。

## 第三方库

- [Boost C++ Libraries](https://www.boost.org/) (Boost Software License)
- [darts-clone](https://github.com/s-yata/darts-clone) (New BSD License)
- [LevelDB](https://github.com/google/leveldb) (New BSD License)
- [libiconv](https://www.gnu.org/software/libiconv/) (LGPL License)
- [marisa-trie](https://github.com/s-yata/marisa-trie) (BSD License)
- [glog](https://github.com/google/glog) (New BSD License)
- [OpenCC](https://github.com/BYVoid/OpenCC) (Apache License 2.0)
- [RIME](https://rime.im) (BSD License)
- [snappy](https://github.com/google/snappy)(BSD License)
- [utfcpp](https://github.com/nemtrif/utfcpp) (Boost Software License)
- [yaml-cpp](https://github.com/jbeder/yaml-cpp) (MIT License)
- [注音仓颉输入法](https://code.google.com/p/android-traditional-chinese-ime/) (Apache License 2.0)

[注音仓颉输入法]: https://code.google.com/p/android-traditional-chinese-ime/
[RIME]: http://rime.im
[OpenCC]: https://github.com/BYVoid/OpenCC
