# protobuf-javalite resolves message fields by name and ships no consumer rules.
-keepclassmembers class * extends com.google.protobuf.GeneratedMessageLite {
    <fields>;
}
