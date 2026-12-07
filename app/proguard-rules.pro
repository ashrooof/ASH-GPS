# Preserve JavaScript bridge methods exposed to the packaged WebView page.
-keepclassmembers class com.ashrooof.ashgps.MainActivity$AshGpsBridge {
    @android.webkit.JavascriptInterface <methods>;
}

# Preserve bridge methods with their annotation for WebView reflection.
-keepattributes JavascriptInterface
