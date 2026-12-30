# Aura ProGuard / R8 Rules
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keep class com.aura.assistant.ai.** { *; }
-keep class com.aura.assistant.memory.** { *; }
-keep class com.aura.assistant.tasks.** { *; }
-keep class com.aura.assistant.automation.Act { *; }
-keep class com.aura.assistant.update.UpdateRelease { *; }
