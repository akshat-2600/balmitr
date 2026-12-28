# Retrofit reads generic signatures and annotations. Preserve persisted worker names.
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,AnnotationDefault
-keep interface org.balmitr.app.data.network.** { *; }
-keep class org.balmitr.app.data.** extends androidx.work.ListenableWorker { *; }
-keep class org.balmitr.app.data.network.** { *; }
-keep class org.balmitr.app.data.local.**Database_Impl { *; }
