# Tree-shake unused library classes and optimize bytecode without obfuscating names
-dontobfuscate
-keepattributes SourceFile,LineNumberTable
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
