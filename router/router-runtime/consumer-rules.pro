# XbotRouter consumer rules — applied to any app/module that depends on router-runtime.
#
# The runtime discovers and instantiates generated classes purely by string FQN:
#   - RouteRoot impls via ServiceLoader (META-INF/services/...RouteRoot)
#   - RouteGroup impls via Class.forName(fqn) in RouteRootLoader
# Because there are no compile-time references to these classes, R8 would strip
# them (and their no-arg constructors) in minified release builds, silently
# breaking all routing. Keep the generated classes and the two marker interfaces.
-keep class com.deep.foresight.router.generated.** { <init>(); }
-keep interface com.deep.foresight.router.core.RouteRoot
-keep interface com.deep.foresight.router.core.RouteGroup
