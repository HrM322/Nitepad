# PDFBox loads fonts, glyph lists and CMaps reflectively.
-keep class com.tom_roush.** { *; }
-dontwarn com.tom_roush.**
-dontwarn java.awt.**
-dontwarn javax.**
-dontwarn org.apache.**
-dontwarn org.bouncycastle.**

# Preserve persisted model enum names.
-keep enum com.xnotes.core.** { *; }

# PDFium JNI accesses this field by name.
-keepclassmembers class com.xnotes.platform.CancelToken { boolean isCancelled; }
