# Kaunokki R8 / ProGuard rules (R8 Full Mode)
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod, SourceFile, LineNumberTable
-renamesourcefileattribute SourceFile

# Keep enum names persisted in SharedPreferences / JSON / cache (.valueOf / .name)
-keep enum fi.kaunokki.v2.data.ThemeMode { *; }
-keep enum fi.kaunokki.v2.data.AppLanguage { *; }
-keep enum fi.kaunokki.v2.data.MealMenuProvider { *; }

# Keep reflection-instantiated Android & WorkManager components
-keep class fi.kaunokki.v2.MainActivity { *; }
-keep class fi.kaunokki.v2.worker.BootCompletedReceiver { *; }
-keep class fi.kaunokki.v2.ui.state.KaunokkiViewModel {
    public <init>(android.app.Application);
}
-keep public class fi.kaunokki.v2.worker.ReminderWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Strip verbose/debug/info logs from release builds
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Suppress benign annotation warnings from transitive dependencies
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
