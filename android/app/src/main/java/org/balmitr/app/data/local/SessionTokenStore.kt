package org.balmitr.app.data.local

/** Callers must coordinate multi-step operations such as refresh and logout. */
interface SessionTokenStore {
    fun read(): TokenPair?
    fun save(tokens: TokenPair)
    fun clear()
}
