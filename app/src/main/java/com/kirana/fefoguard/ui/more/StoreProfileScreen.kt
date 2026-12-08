package com.kirana.fefoguard.ui.more

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.kirana.fefoguard.R
import com.kirana.fefoguard.data.local.entity.StoreProfileEntity
import com.kirana.fefoguard.domain.engine.UpiAddress
import com.kirana.fefoguard.domain.repository.StoreProfileRepository
import com.kirana.fefoguard.ui.component.ConvxButton
import com.kirana.fefoguard.ui.component.Eyebrow
import com.kirana.fefoguard.ui.component.KiranaTextField
import com.kirana.fefoguard.ui.component.LocalChromeInsets
import com.kirana.fefoguard.ui.component.ScreenTitle
import com.kirana.fefoguard.ui.icons.KiranaIcons
import com.kirana.fefoguard.ui.motion.rememberHaptics
import com.kirana.fefoguard.ui.navigation.Destinations
import com.kirana.fefoguard.ui.navigation.sharedBoundsKey
import com.kirana.fefoguard.ui.theme.Kirana
import com.kirana.fefoguard.ui.theme.KiranaShapes
import com.kirana.fefoguard.ui.theme.Space
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class StoreProfileViewModel
    @Inject
    constructor(
        private val storeProfileRepository: StoreProfileRepository,
    ) : ViewModel() {
        val profile: StateFlow<StoreProfileEntity?> =
            storeProfileRepository
                .getStoreProfile()
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(5000),
                    initialValue = null,
                )

        fun saveProfile(
            name: String,
            address: String,
            phone: String,
            gst: String,
            currency: String,
            upiId: String,
        ) {
            viewModelScope.launch {
                storeProfileRepository.upsertStoreProfile(
                    storeName = name,
                    address = address,
                    phone = phone,
                    gstNumber = gst.takeIf { it.isNotBlank() },
                    currencySymbol = currency,
                    upiId = upiId.takeIf { it.isNotBlank() },
                )
            }
        }
    }

/**
 * Store details. The UPI ID is validated as it is typed and previewed as the customer will see it
 * on the payment QR; without one, checkout is cash-only (said plainly, not discovered at the till).
 * Currency is INR only.
 */
@Composable
fun StoreProfileScreen(
    onBack: () -> Unit,
    viewModel: StoreProfileViewModel = hiltViewModel(),
) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val colors = Kirana.colors
    val insets = LocalChromeInsets.current
    val haptics = rememberHaptics()

    var name by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var gst by remember { mutableStateOf("") }
    val currency = "₹"
    var upi by remember { mutableStateOf("") }
    LaunchedEffect(profile) {
        profile?.let {
            name = it.storeName
            address = it.address
            phone = it.phone
            gst = it.gstNumber ?: ""
            upi = it.upiId ?: ""
        }
    }
    val upiError =
        when {
            upi.isNotBlank() && !upi.contains("@") -> stringResource(R.string.upi_error_at)
            upi.contains(" ") -> stringResource(R.string.upi_error_space)
            upi.isNotBlank() && !UpiAddress.isValid(upi) -> stringResource(R.string.upi_error_format)
            else -> null
        }
    val canSave =
        name.isNotBlank() && address.isNotBlank() && phone.isNotBlank() && upiError == null

    Column(
        Modifier
            .fillMaxSize()
            .sharedBoundsKey(screenKey(Destinations.StoreProfile.route))
            .background(colors.canvas)
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(top = insets.calculateTopPadding(), bottom = insets.calculateBottomPadding()),
    ) {
        ScreenTitle(
            stringResource(R.string.store_profile_title),
            eyebrow = stringResource(R.string.store_profile_eyebrow).uppercase(),
        )
        Column(
            Modifier.padding(horizontal = Space.Gutter),
            verticalArrangement = Arrangement.spacedBy(Space.S3),
        ) {
            KiranaTextField(value = name, onValueChange = {
                name = it
            }, label = stringResource(R.string.field_store_name))
            KiranaTextField(value = address, onValueChange = {
                address = it
            }, label = stringResource(R.string.field_address), singleLine = false)
            KiranaTextField(value = phone, onValueChange = {
                phone = it
            }, label = stringResource(R.string.field_phone), keyboardType = KeyboardType.Phone)
            KiranaTextField(value = gst, onValueChange = {
                gst = it
            }, label = stringResource(R.string.field_gst), mono = true)
            KiranaTextField(
                value = upi,
                onValueChange = { upi = it },
                label = stringResource(R.string.field_upi),
                keyboardType = KeyboardType.Email,
                mono = true,
                isError = upiError != null,
                supporting = upiError,
            )
            // What the customer's UPI app will show when scanning the bill's QR.
            AnimatedContent(
                targetState = upi.isNotBlank() && upiError == null,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "upiPreview",
            ) { valid ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(
                            KiranaShapes.Md,
                        ).background(
                            if (valid) colors.accentSoft else colors.surfaceSunk,
                        ).padding(Space.S4),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        if (valid) KiranaIcons.Qr else KiranaIcons.Cash,
                        contentDescription = null,
                        tint = if (valid) colors.accent else colors.inkSecondary,
                        modifier = Modifier.size(28.dp),
                    )
                    Spacer(Modifier.width(Space.S3))
                    if (valid) {
                        Column {
                            Eyebrow(stringResource(R.string.upi_preview_title).uppercase())
                            Text(
                                name.ifBlank {
                                    "—"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.ink,
                            )
                            Text(upi, style = Kirana.type.code, color = colors.inkSecondary)
                        }
                    } else {
                        Text(
                            stringResource(R.string.upi_preview_none),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.inkSecondary,
                        )
                    }
                }
            }
            KiranaTextField(
                value = stringResource(R.string.currency_inr),
                onValueChange = {},
                label = stringResource(R.string.field_currency),
                readOnly = true,
            )
            Spacer(Modifier.height(Space.S3))
            ConvxButton(
                text = stringResource(R.string.store_profile_save),
                onClick = {
                    haptics.confirm()
                    viewModel.saveProfile(name, address, phone, gst, currency, upi)
                    onBack()
                },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                enabled = canSave,
            )
        }
    }
}
