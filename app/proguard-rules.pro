# NewPipe Extractor uses Rhino for player JavaScript.
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-dontwarn org.mozilla.javascript.tools.**
-keepclassmembers class * extends org.schabi.newpipe.extractor.downloader.Downloader { *; }
