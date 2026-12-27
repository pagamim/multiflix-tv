package com.application.multiflix

object TestFixtures {
    fun load(name: String): String =
        TestFixtures::class.java.classLoader
            ?.getResourceAsStream("fixtures/$name")
            ?.bufferedReader(Charsets.UTF_8)
            ?.use { it.readText() }
            ?: error("Fixture não encontrada: $name")
}
