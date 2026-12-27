package dev.qborder.argon.gui.options

import java.util.function.Consumer
import java.util.function.Supplier

interface OptionBinding<T> {
    fun get(): T
    fun set(value: T)

    companion object {
        fun <T> of(getter: Supplier<T>, setter: Consumer<T>): OptionBinding<T> =
            object : OptionBinding<T> {
                override fun get(): T = getter.get()
                override fun set(value: T) = setter.accept(value)
            }
    }
}
