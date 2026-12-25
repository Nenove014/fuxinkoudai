# 混淆字典：类/方法/字段使用短随机风格命名
-obfuscationdictionary obfuscation-dictionary.txt

# Release 构建剥离日志：避免支付参数、设备 JSON、token 交互等进入 logcat
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
    public static int wtf(...);
    public static int println(...);
    public static boolean isLoggable(...);
}

# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.fengshao.school.**$$serializer { *; }
-keepclassmembers class com.fengshao.school.** { *** Companion; }
-keepclasseswithmembers class com.fengshao.school.** { kotlinx.serialization.KSerializer serializer(...); }

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**

# 支付宝 SDK（电费充值）：官方要求保留全部类，否则 payV2 内部反射会失败
-keep class com.alipay.android.app.IAlixPay { *; }
-keep class com.alipay.android.app.IAlixPay$Stub { *; }
-keep class com.alipay.android.app.IRemoteServiceCallback { *; }
-keep class com.alipay.android.app.IRemoteServiceCallback$Stub { *; }
-keep class com.alipay.sdk.app.PayTask { *; }
-keep class com.alipay.sdk.app.AuthTask { *; }
-keep class com.alipay.sdk.app.H5PayCallback { *; }
-keep class com.alipay.sdk.util.** { *; }
-keep class com.alipay.android.phone.** { *; }
-keep class com.ta.utdid2.** { *; }
-keep class com.ut.device.** { *; }
-dontwarn com.alipay.**
-dontwarn com.ta.utdid2.**
-dontwarn com.ut.device.**