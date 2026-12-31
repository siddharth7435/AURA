# NewPipe Extractor uses Rhino for player JavaScript.
-keep class org.mozilla.javascript.* { *; }
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.javascript.engine.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-dontwarn org.mozilla.javascript.JavaToJSONConverters
-dontwarn org.mozilla.javascript.tools.**

# Rhino's optional desktop integrations are not used by NewPipe's interpreted
# JavaScript path. Android does not provide these Java SE/JDK packages.
-dontwarn java.beans.**
-keep class javax.script.** { *; }
-dontwarn javax.script.**
-keep class jdk.dynalink.** { *; }
-dontwarn jdk.dynalink.**

-keepclassmembers class * extends org.schabi.newpipe.extractor.downloader.Downloader { *; }
