# 212 Tuner release keep rules.
# Compose, CameraX, and TensorFlow Lite ship consumer rules; keep app entry points
# and optional detector classes that R8 cannot see through reflection.

-keep class com.ryanbond.tuner212.MainActivity { *; }
-keep class com.ryanbond.tuner212.TunerApp { *; }
-keep class com.ryanbond.tuner212.TuneViewModel { *; }
-keep class com.ryanbond.tuner212.training.TrainingUploadWorker { *; }

-keep class org.tensorflow.lite.** { *; }
-dontwarn org.tensorflow.**

-keep class androidx.camera.** { *; }
-dontwarn androidx.camera.**

-keepclassmembers class * {
    @androidx.compose.runtime.Composable <methods>;
}

-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod
