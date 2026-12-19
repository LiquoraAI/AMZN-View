# AMZN View 2.4

[**在 Android 电视上试用**](#先在电视上准备-kodi)　·　[反馈问题](https://github.com/LiquoraAI/AMZN-View/issues/new)

面向电视遥控器的 Prime Video 选片界面，包名为 `tv.local.usview`。Android 客户端负责海报、搜索和选集，同一台电视上的 Kodi 负责登录和播放。独立开发，与 Amazon 和 Kodi 项目无隶属关系。需要本人有权使用的账号及相应地区的观看权限。仓库不含节目、账号、授权数据或 DRM 组件。

![AMZN View 搜索结果，遥控器焦点停在 Clarkson’s Farm](docs/screenshots/home.png)

选中剧集后，用左右键浏览每一集的简介，按确定键播放。

![AMZN View 第一季选集页与字幕偏好](docs/screenshots/episodes.png)

## 先在电视上准备 Kodi

测试环境是 Android 9（API 28、32 位 ARM）。使用支持相应 DRM 的设备。即便具备 Widevine L1，也无法保证每部节目都能播放或达到特定清晰度。

1. 安装 [Kodi for Android](https://kodi.tv/download/android/)，首次运行并完成权限设置。测试版本为 Kodi 21.3 Omega，包名为 `org.xbmc.kodi`，使用默认用户配置。
2. 在 Kodi 插件库中安装并启用 InputStream Adaptive，测试版本为 21.5.25。二进制插件需与 Kodi 版本和 CPU 架构匹配。
3. 按 [Sandmann79 的上游说明](https://github.com/Sandmann79/xbmc) 安装 Python 3 插件库及 Amazon VOD。测试使用 [1.2.5 beta1 的源码快照](https://github.com/Sandmann79/xbmc/tree/591d265c0f49ab5d14404e5e5687e37e8d1f30b1/plugin.video.amazon-test)。插件库里的稳定版可能不同。需要复现该版本时，从对应提交取出整个 `plugin.video.amazon-test` 文件夹，把它作为 ZIP 唯一顶层目录，在 Kodi 的 Install from zip file 中选择这个包。安装第三方插件前请审查来源。
4. 让 Kodi 解析 [插件声明的依赖](https://github.com/Sandmann79/xbmc/blob/591d265c0f49ab5d14404e5e5687e37e8d1f30b1/plugin.video.amazon-test/addon.xml)，包括 BeautifulSoup4、MechanicalSoup、PyXBMCt、InputStream Helper、Requests、PyAutoGUI 和 AmazonCaptcha。下游还可能用到 Pillow、six 和 SoupSieve。不要在 Mac 的系统 Python 里安装这些模块来替代电视端依赖。
5. 在 Amazon VOD 设置中选择 Android 数据源，使用 InputStream 播放。在 Connection 中登录，优先用浏览器在 Amazon 官方域名完成验证。先在 Kodi 内搜索并试播一集，再部署 AMZN View。插件登录回调链接可能包含一次性授权码，不要分享或提交到 issue。

## 遥控器与界面

打开 AMZN View 会自动唤起 Kodi。顶部用左右键选择首页、电影、电视剧、我的片单、搜索或字幕。按上、下切换栏目，左右选择节目，确定打开分季、分集或播放。选中节目后，大图区显示片名和可用简介。全屏点播时，左右键每次回退或快进 10 秒，同方向 650 毫秒内的重复按键合并处理。从 AMZN View 开始全屏播放后，按返回会停止播放并回到选集页。菜单中按返回逐级退出，停止播放后回到选片页面。

同一季内有连续编号的下一集时，片尾最后 85 秒内会提示一次。选择 Play next 可立即切换，10 秒不选则继续观看。正常结束后返回列表并选中下一集。若片尾进度连续 25 秒停滞且未暂停，服务会尝试结束播放。Kodi 进程崩溃时可能需要手动重新打开 AMZN View。

2.4 需要同时更新电视客户端和 service.usview。播放前，服务会尝试在 Kodi 前台显示 AMZN View 加载页，等全屏视频窗口打开再关闭。可在 AMZN View 选择续播或从头播放。登录、错误提示及未识别的续播对话框仍需在 Kodi 中处理。若超过 50 秒仍未进入全屏，遮罩会自行关闭。冷启动和系统切换过程中仍可能短暂显示 Kodi。

默认优先普通话，其次为中文音轨（排除标明粤语的音轨），再选英语原声。字幕独立选择，优先简体中文，其次英文 CC 和普通英文。升级到 2.2 后首次使用会重设为简中优先。全屏播放时关闭控制栏后按方向上，在英文、简体中文和关闭字幕之间循环。缺失的语言会跳过。播放时切换只影响本次观看，顶部按钮保存下次的字幕偏好。字幕字体由 Kodi 管理。

「继续观看」使用 Prime Video 的 Continue watching 栏目，内容取决于当前账号和档案。要先选季再选集，在 Amazon VOD 的 Android 数据源设置中开启按剧集显示（disptvshow）。缺少封面的季会尝试使用分集海报，其余缺图项目显示图卡。

首页保留最近一次的展示信息，启动时重新核对在线列表和播放 ID。当前页面优先加载可见海报，空闲时逐张缓存其余海报。海报磁盘缓存上限约 128 MiB，达到上限会清理旧文件。图片链接变化时使用新图；链接不变时，超过 12 小时再次访问会按服务器支持情况发送条件请求。后台加载在离开页面后停止。切换用户时可清除应用数据以移除本地展示记录。

## 代码导读

| 文件 | 职责 |
| --- | --- |
| [Home.java](src/Home.java) | 原生电视界面、海报、搜索、唤起 Kodi 和本地通信 |
| [service.py](service.usview/service.py) | 在 Kodi 进程中调用 JSON-RPC，处理目录、播放和返回 |
| [audio.py](service.usview/audio.py) | 选择英语言轨，过滤口述和对白增强版本 |
| [toggle.py](service.usview/toggle.py) 与 [keys.xml](service.usview/keys.xml) | 字幕切换及播放期间的遥控器映射 |
| [deploy-service.sh](deploy-service.sh) | 部署配套服务，使用临时 F10 键位执行 enable.py 后移除临时文件 |

客户端只使用 Android 平台库。Kodi 内的 Python 服务只监听电视本机 `127.0.0.1:38476`，无需开启 Kodi 的网络遥控或向局域网开放端口。请求使用本地生成的配对值，Kodi 服务在本机 catalog.db 中保存节目 ID 和插件路径，以便重启后继续选集。刷新列表时清理超过 30 天未更新的记录。另保存最近一次播放状态供客户端返回时读取。能读取 APK 或 Kodi 文件的本机应用也可能取得配对值。请仅在可信设备上安装，不要分发个人构建的 APK。

## 从源码构建

使用 macOS 和 JDK 17。脚本使用 macOS 版 AAPT2，默认查找 Homebrew 的 openjdk@17，也会查找 PATH。准备 bash、curl、zip、unzip、openssl、shasum 和 Android Platform Tools 的 adb。无需 Android Studio 或 Gradle。

[依赖清单](buildtools/dependencies.lock) 逐项记录 SHA-256、文件名和下载地址。[下载脚本](buildtools/fetch) 校验文件后提取 Android API 35 的 android.jar 和 AAPT2 8.7.3。编译使用 javac、R8/D8 8.7.18 和 apksig 8.7.3。应用最低 API 28，目标 API 34。


```sh
git clone https://github.com/LiquoraAI/AMZN-View.git
cd AMZN-View
bash buildtools/fetch
bash build.sh
```

构建完成后脚本验证 APK 签名并输出 SHA-256。第一次构建生成独立的 signing.p12 和 signing.pass。请私下备份，后续覆盖安装需沿用原签名。可用 SIGNING_DIR 指定已有签名目录，若存在 .signing-dir 则优先使用其中的路径。请勿上传签名、密码或个人设备设置。

## 安装与验证

电视开启 ADB 调试，在电视端确认授权。下面的命令在项目根目录运行。先将 TV 改成自己的设备地址，USB 连接可跳过 adb connect 并使用设备序列号。

```sh
TV='电视地址:5555'
adb connect "$TV"
adb devices
export ANDROID_SERIAL="$TV"
adb install -r USView.apk
bash deploy-service.sh
adb shell am start -n tv.local.usview/.Home
adb disconnect "$TV"
```

**部署脚本会停止并重启 Kodi，中断当前播放。** 它需要 ADB 能写入默认 Kodi 目录 `/sdcard/Android/data/org.xbmc.kodi/files/.kodi`。部分新版 Android 会限制访问，遇到拒绝时请停止部署。首次构建产生 local/key，APK 和服务必须使用同一份。重新生成后需要同时更新两端。

- 验收时先关闭 Kodi，再打开 AMZN View，确认海报出现、能进入剧集、播放、切换字幕和停止返回。
- 若无法连接，在 Kodi 的 My add-ons → Services 中检查 AMZN View 是否启用。启动较慢时临时按键可能未生效，可以手动启用。确认两端配对值一致，不要把配对值打印到日志。
- 如果 Kodi 重启后旧的节目卡片打不开，重新搜索以获取新的会话 ID。若直接在 Kodi 中也无法播放，请先检查账号授权、数据源和 InputStream Adaptive。
- 卸载前停止播放，在 Kodi 中停用 AMZN View 服务，移除该插件和 Android 客户端。异常退出若遗留快捷键，可清理 Kodi 用户目录下的 keymaps/usview_cc.xml 并重启 Kodi。

### 本机续播

2.4 的首页「继续观看」以单集或电影为单位。播放满 5 秒后定期保存进度，正常停止时更新，进入片尾并结束后从续播列表移除。按确定可选择从记录时间继续或从头播放。有分季信息时还可以打开本季列表。「Amazon · 最近观看」保留平台返回的合集。

记录保存在 Kodi 当前配置的 service.usview/catalog.db 中。启动时尝试导入能匹配本机目录的 Amazon VOD 旧进度，部分旧记录可能缺少海报或季名。记录不跨设备同步，同一 Kodi 配置的用户会共享本地记录。切换账号时如需清除这些记录，请退出 Kodi 后删除该服务的 catalog.db 并重新加载片库。
