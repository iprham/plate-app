-keep class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**

# Vosk / JNA (speech recognition)
-keep class com.sun.jna.* { *; }
-keepclassmembers class * extends com.sun.jna.* { public *; }
-keep class org.vosk.** { *; }
-dontwarn java.awt.**
-dontwarn com.sun.jna.**
