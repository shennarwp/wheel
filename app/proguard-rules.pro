# The source is public. Readable names keep its crash reports useful, and cost little.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable

# Android and Glance create these by name.
-keep class * extends androidx.work.ListenableWorker { <init>(android.content.Context, androidx.work.WorkerParameters); }
-keep class * implements androidx.glance.appwidget.action.ActionCallback { <init>(); }
