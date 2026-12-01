package com.lere.cartube

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ItemList
import androidx.car.app.model.Row
import androidx.car.app.model.SearchTemplate
import androidx.car.app.model.Template

/** Buscador con el teclado de Android Auto (o dictado por voz). */
class SearchScreen(
    carContext: CarContext,
    initialText: String = "",
    private val onSearch: (String) -> Unit,
) : Screen(carContext) {

    private var currentText = initialText

    override fun onGetTemplate(): Template {
        val items = ItemList.Builder()
        if (currentText.isNotBlank()) {
            items.addItem(
                Row.Builder()
                    .setTitle("Buscar \"$currentText\" en YouTube")
                    .setOnClickListener { submit(currentText) }
                    .build()
            )
        }
        return SearchTemplate.Builder(object : SearchTemplate.SearchCallback {
            override fun onSearchTextChanged(searchText: String) {
                currentText = searchText
                invalidate()
            }

            override fun onSearchSubmitted(searchText: String) {
                submit(searchText)
            }
        })
            .setHeaderAction(Action.BACK)
            .setSearchHint("Buscar en YouTube")
            .setInitialSearchText(currentText)
            .setShowKeyboardByDefault(true)
            .setItemList(items.build())
            .build()
    }

    private fun submit(text: String) {
        if (text.isBlank()) return
        onSearch(text.trim())
        screenManager.pop()
    }
}
