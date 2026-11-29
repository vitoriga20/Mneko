<!--
SPDX-FileCopyrightText: 2015 - 2024 Rime community

SPDX-License-Identifier: GPL-3.0-or-later
-->

# 喵语 (Mneko)

An Android input method built on the Rime engine: every sentence you commit ends with a meow, followed by a kaomoji chosen from its mood.

[![License: GPL v3](https://img.shields.io/badge/License-GPL%20v3-blue.svg)](https://www.gnu.org/licenses/gpl-3.0)

English | [简体中文](README_sc.md) | [繁體中文](README_tc.md)

## About

喵语 (Mneko) is a local-first Android input method. Typing, decoding and mood classification all run on the device: the app requests no `INTERNET` permission, ships no analytics, and never sends your input anywhere.

- **Offline by design** — no network permission, no remote config.
- **Mood-aware kaomoji** — a 12-class emotion model picks a matching kaomoji for each sentence, with the rule engine as fallback.
- **Rime inside** — schemas, dictionaries and `.trime.yaml` themes stay compatible with the Rime ecosystem.
- **Quiet UI** — no extra overlays, hints or status-bar changes.

## Privacy

喵语 does not request the `INTERNET` permission. Input text, the mood model and the kaomoji library stay on the device; nothing is uploaded and no usage statistics are collected.

## Builds

Builds are produced from this repository. See the developer instructions below.

## Attribution

喵语 is a derivative work of [Trime](https://github.com/osfans/trime), the Android frontend of [RIME](https://rime.im), licensed under **GPL-3.0-or-later**. Upstream copyright notices are preserved in every source file, in `LICENSE` and in `AUTHORS`; the Rime-based input architecture, the built-in themes and the bundled libraries come from that project. 喵语 itself is released under the same license.

## Getting Started for developer

### Prepare

#### Requirements:

- Android SDK and Android NDK
  * If you are new to Android development, please install [Android Studio](https://developer.android.com/studio).

- JDK (OpenJDK) 17
- Python 3 (required by OpenCC to generate dictionary text files)

#### Prerequisites for Windows

Symbolic links will be created according to current build configurations, developers need:

- Enable [Developer Mode](https://learn.microsoft.com/en-us/windows/apps/get-started/enable-your-device-for-development) so that symlinks can be created without administrator privilege.

- Enable symlink support for `git`:

  ```powershell
  git config --global core.symlinks true
  ```

If you cannot or wouldn't like to enable anything, it doesn't matter. Copying will be used instead when error on creating symbolic links.

### Build

#### 1. Clone this project and fetch all submodules:

```sh
git clone https://github.com/vitoriga20/Mneko.git
git submodule update --init --recursive
# use partial clone to save time
git submodule update --init --recursive --filter=blob:none
```

#### 2. Debug version without signature:

```sh
# On Linux or macOS
make debug

# On Windows
.\gradlew assembleDebug
```

#### 3. Release version with signture:

Create `keystore.properties` file which contains following contents for [signing information](https://developer.android.com/studio/publish/app-signing.html):

```gradle.properties
storePassword=myStorePassword
keyPassword=mykeyPassword
keyAlias=myKeyAlias
storeFile=myStoreFileLocation
```

Then, you may run:

```sh
# On Linux or macOS
make release

# On Windows
.\gradlew assembleRelease
```

### Troubleshooting

```
Target "boost_log_setup" links to target "Boost::coroutine" but the target was not found.
```

Run `make clean` on Linux or macOS, or run `.\gradlew clean` on Windows.

Other issues:

1. Try `make clean`
2. Make sure your repo is up-to-date. If one or more submodules are modified, also make sure they are compatible with the current version.
3. If the problem still exists(very unlikely), try to make a new clone.
4. Check if this is there is an issue/PR related to your problem. If yes, try their solutions.
5. If none of them works, you may make an issue to ask for help.(optional)

## Acknowledgments

- [Trime](https://github.com/osfans/trime) and the Rime community — the input method architecture, build system, built-in themes and dictionaries this project is derived from. The full upstream contributor list is kept in `AUTHORS`.
- [RIME](https://rime.im), [OpenCC](https://github.com/BYVoid/OpenCC) and the other libraries listed below.

## Third Party Libraries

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
- [Android Traditional Chinese IME](https://code.google.com/p/android-traditional-chinese-ime/) (Apache License 2.0)

[Android Traditional Chinese IME]: https://code.google.com/p/android-traditional-chinese-ime/
[RIME]: http://rime.im
[OpenCC]: https://github.com/BYVoid/OpenCC
