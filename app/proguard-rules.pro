# Keep Retrofit/Gson models and Tink/LibVLC classes
-keepattributes Signature
-keepattributes *Annotation*
-dontwarn okhttp3.**
-dontwarn retrofit2.**
-keep class com.matinee.tv.data.remote.model.** { *; }
-keep class com.matinee.tv.data.updater.UpdateManifest { *; }
-keep class org.videolan.libvlc.** { *; }
