# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details see:
#   http://developer.android.com/guide/developing/tools/proguard.html

# Block Brain is pure Java + Android framework code with no reflection
# and no third-party SDKs, so a broad keep is the safe default for R8.
-keep class com.mobodevs.blockbrain.** { *; }

# If you keep WebView with JS, uncomment the following and specify the
# JavaScript interface class name.
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# If you keep line numbers for debugging, uncomment the following.
#-keepattributes SourceFile,LineNumberTable
