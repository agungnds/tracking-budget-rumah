-keepattributes *Annotation*
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.agung.budgetrumah.MainActivity$AndroidHttpBridge { *; }
