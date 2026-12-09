package cm.aptoide.pt.test.fakes

import java.lang.reflect.Proxy

/**
 * An implementation of the interface [T] whose every method fails.
 *
 * A fake delegates to it and overrides what its tests use: `class FakeApi : Api by notFaked()`.
 * It then needs neither to spell out the methods they do not use nor to change when the
 * interface gains one, which a generated interface does whenever its contract grows.
 */
inline fun <reified T : Any> notFaked(): T = Proxy.newProxyInstance(
  T::class.java.classLoader,
  arrayOf(T::class.java),
) { _, method, _ ->
  error("${T::class.java.simpleName}.${method.name} is not faked")
} as T
