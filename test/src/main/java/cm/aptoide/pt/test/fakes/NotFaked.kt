package cm.aptoide.pt.test.fakes

import java.lang.reflect.Proxy

/**
 * An implementation of the interface [T] whose every method fails.
 *
 * A fake delegates to it and overrides what its tests use: `class FakeApi : Api by notFaked()`.
 * It then needs neither to spell out the methods they do not use nor to change when the
 * interface gains one, which a generated interface does whenever its contract grows.
 */
inline fun <reified T : Any> notFaked(): T = notFaked(T::class.java)

fun <T : Any> notFaked(type: Class<T>): T = checkNotNull(
  type.cast(
    Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { proxy, method, arguments ->
      // What every object answers, so that it can sit in a collection or a failure message
      when {
        method.declaringClass != Any::class.java ->
          error("${type.simpleName}.${method.name} is not faked")

        method.name == "equals" -> proxy === arguments?.firstOrNull()
        method.name == "hashCode" -> System.identityHashCode(proxy)
        else -> "notFaked<${type.simpleName}>"
      }
    }
  )
)
