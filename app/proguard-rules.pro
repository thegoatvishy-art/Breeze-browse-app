# Breeze Browser R8 rules — minimal and reflection-free.
# AndroidX / Compose ship their own consumer ProGuard rules.

# Strip verbose debug logging in release builds.
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
    public static int i(...);
}

# Preserve WebView @JavascriptInterface bridge methods (including future PickerJsBridge).
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keepattributes JavascriptInterface
-keep class app.breeze.browser.browser.**$PickerJsBridge {
    <methods>;
}
-keep class app.breeze.browser.browser.**$PasswordJsBridge {
    <methods>;
}
-keep class app.breeze.browser.browser.**$BreezeAdBlockBridge {
    <methods>;
}

# Media3 1.5.1 ExoPlayer, extractors, subtitle parsers, data sources, and SubtitleView.
-keep class androidx.media3.exoplayer.** { *; }
-keep class androidx.media3.extractor.** { *; }
-keep class androidx.media3.datasource.** { *; }
-keep class androidx.media3.ui.** { *; }
-dontwarn com.google.android.exoplayer2.**
-dontwarn androidx.media3.**

