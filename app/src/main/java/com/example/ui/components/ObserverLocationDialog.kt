package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.domain.ObserverLocation

private val presetGroundStations = listOf(
    ObserverLocation("San Francisco", 37.7749, -122.4194, 25.0),
    ObserverLocation("Cape Canaveral", 28.3922, -80.6077, 3.0),
    ObserverLocation("London", 51.5074, -0.1278, 15.0),
    ObserverLocation("Tokyo", 35.6762, 139.6503, 40.0),
    ObserverLocation("Sydney", -33.8688, 151.2093, 20.0),
    ObserverLocation("Kourou", 5.2360, -52.7686, 10.0)
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ObserverLocationDialog(
    currentObserver: ObserverLocation,
    isFetchingGps: Boolean,
    onDismiss: () -> Unit,
    onRequestGps: () -> Unit,
    onSaveLocation: (ObserverLocation) -> Unit
) {
    val context = LocalContext.current
    var nameInput by remember(currentObserver) { mutableStateOf(currentObserver.name) }
    var latInput by remember(currentObserver) { mutableStateOf("%.4f".format(currentObserver.latitudeDeg)) }
    var lonInput by remember(currentObserver) { mutableStateOf("%.4f".format(currentObserver.longitudeDeg)) }
    var permissionDeniedNote by remember { mutableStateOf(false) }

    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val granted = perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            perms[Manifest.permission.ACCESS_FINE_LOCATION] == true
        if (granted) {
            permissionDeniedNote = false
            onRequestGps()
        } else {
            permissionDeniedNote = true
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = {
            Text(
                text = "Observer Ground Station",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Used for look angles (Az/El), dish alignment skew, GNSS DOP, and pass predictions.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedButton(
                    onClick = {
                        val hasCoarse = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasCoarse) {
                            onRequestGps()
                        } else {
                            locationLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                    Manifest.permission.ACCESS_FINE_LOCATION
                                )
                            )
                        }
                    },
                    enabled = !isFetchingGps,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("use_gps_button")
                ) {
                    if (isFetchingGps) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.GpsFixed,
                            contentDescription = "Use device GPS",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isFetchingGps) "Acquiring GPS Fix..." else "Use Device GPS Location",
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                if (permissionDeniedNote) {
                    Text(
                        text = "Location permission declined. Enter coordinates or pick a station below.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = "PRESET STATIONS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    presetGroundStations.forEach { preset ->
                        FilterChip(
                            selected = nameInput == preset.name,
                            onClick = {
                                nameInput = preset.name
                                latInput = "%.4f".format(preset.latitudeDeg)
                                lonInput = "%.4f".format(preset.longitudeDeg)
                            },
                            label = {
                                Text(preset.name, style = MaterialTheme.typography.labelSmall)
                            }
                        )
                    }
                }

                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("Station Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = latInput,
                        onValueChange = { latInput = it },
                        label = { Text("Lat (-90..90)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("observer_lat_input")
                    )
                    OutlinedTextField(
                        value = lonInput,
                        onValueChange = { lonInput = it },
                        label = { Text("Lon (-180..180)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("observer_lon_input")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val lat = latInput.toDoubleOrNull()?.coerceIn(-89.9, 89.9) ?: currentObserver.latitudeDeg
                    val lon = lonInput.toDoubleOrNull()?.coerceIn(-180.0, 180.0) ?: currentObserver.longitudeDeg
                    onSaveLocation(
                        ObserverLocation(
                            name = nameInput.ifBlank { "Custom Station" },
                            latitudeDeg = lat,
                            longitudeDeg = lon,
                            altitudeMeters = currentObserver.altitudeMeters,
                            isGps = false
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.testTag("save_observer_button")
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
