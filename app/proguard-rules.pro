# Telltale reads a few platform values by reflection; keep nothing of ours renamed that reflection needs.
# PowerProfile, IBatteryStats and AppOpsManager are platform classes, so only our own entry points matter here.
-keep class app.veyl.** extends android.app.Service { *; }
-keep class app.veyl.** extends android.content.BroadcastReceiver { *; }
-keep class app.veyl.** extends android.app.job.JobService { *; }
-keepattributes SourceFile,LineNumberTable
