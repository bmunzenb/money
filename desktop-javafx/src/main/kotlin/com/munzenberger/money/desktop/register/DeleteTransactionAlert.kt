package com.munzenberger.money.desktop.register

import com.munzenberger.money.data.api.transaction.TransactionId
import com.munzenberger.money.desktop.strings
import javafx.scene.control.Alert
import javafx.scene.control.Button
import javafx.scene.control.ButtonBar
import javafx.scene.control.ButtonType
import javafx.stage.Window

/**
 * Asks the user to confirm deleting a UI state's pending deletion, one at a time: [render] shows the alert if there's a
 * pending deletion and no alert is already showing. Choosing Delete calls [onConfirm]; closing it any other way calls
 * [onDismiss], to clear the pending deletion in the ViewModel. Cancel is the default button, so pressing Enter doesn't
 * delete the transaction.
 */
class DeleteTransactionAlert(
    private val onConfirm: () -> Unit,
    private val onDismiss: () -> Unit,
) {
    private var alert: Alert? = null

    fun render(pendingDeletion: TransactionId?, owner: Window?) {
        if (pendingDeletion == null || alert != null) return
        val deleteButton = ButtonType(
            strings.getString("delete_transaction_confirm_button_title"),
            ButtonBar.ButtonData.OK_DONE,
        )
        alert = Alert(
            Alert.AlertType.CONFIRMATION,
            strings.getString("delete_transaction_confirm_message"),
            deleteButton,
            ButtonType.CANCEL,
        ).apply {
            title = strings.getString("delete_transaction_confirm_title")
            headerText = null
            owner?.let(::initOwner)
            (dialogPane.lookupButton(deleteButton) as Button).isDefaultButton = false
            (dialogPane.lookupButton(ButtonType.CANCEL) as Button).isDefaultButton = true
            setOnHidden {
                val isConfirmed = result == deleteButton
                alert = null
                if (isConfirmed) onConfirm() else onDismiss()
            }
            show()
        }
    }
}
