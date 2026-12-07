package io.github.prefectatearth.midiconnection.di

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey

typealias NavScope = EntryProviderScope<NavKey>.(backStack: NavBackStack<NavKey>) -> Unit
