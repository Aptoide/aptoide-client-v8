# Gson reads the generated device API models by reflection: fields, and the names the enum
# constants are annotated with
-keep class cm.aptoide.pt.device_api.generated.model.** { *; }
-keep class cm.aptoide.pt.device_api.editorial.generated.model.** { *; }
-keep class cm.aptoide.pt.device_api.auth.generated.model.** { *; }

# The unions are found through the @JsonAdapter on each type, and their readers are built by
# reflection
-keep class cm.aptoide.pt.device_api.union.** { *; }
