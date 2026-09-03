/*
 * Copyright (c) 2025 Proton AG
 * This file is part of Proton AG and Proton Authenticator.
 *
 * Proton Authenticator is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Proton Authenticator is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with Proton Authenticator.  If not, see <https://www.gnu.org/licenses/>.
 */

package proton.android.authenticator.shared.ui.domain.components.textfields

import androidx.compose.foundation.clickable
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import proton.android.authenticator.shared.ui.R
import proton.android.authenticator.shared.ui.domain.theme.Theme

@Composable
fun FormPlainTextField(
    value: String,
    label: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    isRequired: Boolean = false,
    isSingleLine: Boolean = true,
    enableQuickClear: Boolean = true
) {
    FormTextField(
        value = value,
        label = label,
        placeholder = placeholder,
        onValueChange = onValueChange,
        modifier = modifier,
        isError = isError,
        isRequired = isRequired,
        isSingleLine = isSingleLine,
        trailingIcon = {
            if (enableQuickClear && value.isNotEmpty()) {
                Icon(
                    modifier = Modifier
                        .clickable { onValueChange("") },
                    painter = painterResource(id = R.drawable.ic_cross),
                    contentDescription = null,
                    tint = Theme.colorScheme.textWeak
                )
            }
        }
    )
}
