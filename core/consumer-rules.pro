-keep class kotlinx.coroutines.CompletableDeferred {
    *;
}

-keep class kotlin.Unit {
    *;
}

# 保留 JNI 桥接对象、回调接口与核心序列化/Parcelable 模型，避免 R8 裁剪或改名
-keep class com.github.kr328.clash.core.bridge.** {
    *;
}

-keep class com.github.kr328.clash.core.model.** {
    *;
}

-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt # core serialization annotations

# kotlinx-serialization-json specific. Add this if you have java.lang.NoClassDefFoundError kotlinx.serialization.json.JsonObjectSerializer
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
