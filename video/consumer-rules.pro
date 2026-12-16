# MediaCodec integration uses platform APIs directly.

# The WebRTC native library resolves these Java classes and callbacks by their exact JNI names.
# The prefixed/stripped WebRTC AAR does not ship consumer rules of its own.
-keep class livekit.org.webrtc.** { *; }
# JNI_OnLoad in WebRTC 150 calls these by name outside the WebRTC package.
# Retaining only the native entry points lets R8 discard the unused class-loader setter.
-keep class livekit.org.jni_zero.JniZero {
    private static java.lang.Object[] init();
    private static void crashIfMultiplexingMisaligned(long, long);
}
