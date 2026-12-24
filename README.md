# YouTube TV app without ads

An Android TV app that plays YouTube without ads and looks and works like YouTube's own TV app. It's [Electric Eel](https://github.com/cygnusx-1-org/electriceel), itself a fork of [SmartTube](https://github.com/yuliskov/SmartTube), with the menus, player and subtitles changed. All the hard parts, playing the videos and skipping the ads, are their work.

What's different here:

- Subtitles are white on a dark see-through box, like YouTube's. You can switch to plain text with a shadow or an outline.
- You can have subtitles on by default. Your TV's language is at the top of the list.
- The `>>` that captions put before each speaker is gone, and captions typed in all capitals are turned into normal sentences.
- Hold an item in the side menu to move it, or use Edit at the bottom.
- There's a Refresh button at the end of Home.
- The gear in the player opens a short menu with quality and speed in it. The long one is still there under More.
- Subtitles move up while the player's buttons are showing.
- If YouTube doesn't answer, the page asks again by itself. It also reloads once the Wi-Fi is back.
- Smaller card pictures, so scrolling is smoother on projectors and sticks with 2 GB of memory.
- Movies with copy protection don't play in here. They open in YouTube's own app if you have it.
- No crash reporter, and it doesn't update itself.

It needs Android 7 or newer and a remote. It isn't made by YouTube or Google.

## Install

Get the APK from [Releases](https://github.com/new-usemame/yttv/releases) and put it on your TV, with `adb install` or the Downloader app. It's the `armeabi-v7a` one, which most sticks, boxes and projectors can run. For a device that only takes 64-bit apps, build it yourself.

New versions show up there too. The app won't tell you about them.

## Build

You need JDK 25 and the Android SDK, and three folders next to each other:

```
git clone https://github.com/new-usemame/yttv electriceel
git clone https://github.com/cygnusx-1-org/MediaServiceCore
git clone https://github.com/cygnusx-1-org/SharedModules
git -C MediaServiceCore checkout ddef890dc516d4457e57ee5fb06bfd134b7160d7
git -C SharedModules checkout 6cb5ef4e6ed88a420dd28baf8c074eb09a5fca15
cd electriceel
./gradlew :smarttubetv:assembleStstableRelease
```

The APKs end up in `smarttubetv/build/outputs/apk/ststable/release`. Sign them with your own key, then `adb install` the one for your device (`armeabi-v7a` for most sticks and projectors).

If you were using SmartTube or Electric Eel, this installs next to it and doesn't touch it.

## Problems

If a video won't play, check whether Electric Eel's latest version plays it. If that fails too, it's best reported there. Anything about the menus or subtitles, open an issue here.

MIT license, same as SmartTube.
