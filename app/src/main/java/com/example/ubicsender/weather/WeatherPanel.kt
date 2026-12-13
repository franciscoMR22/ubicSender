package com.example.ubicsender.weather

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.ubicsender.R
import kotlinx.coroutines.launch
import java.util.Locale

data class WeatherPoint(val latitude: Double, val longitude: Double)

private enum class WeatherTarget { CURRENT_POSITION, MAP_POINT }

private sealed interface WeatherUiState {
    data object Idle : WeatherUiState
    data object Loading : WeatherUiState
    data class Loaded(
        val forecast: WeatherForecast,
        val queriedPoint: WeatherPoint,
        val queriedAt: String,
    ) : WeatherUiState
    data class Failed(val error: WeatherError) : WeatherUiState
}

/**
 * La consulta se realiza solo al pulsar «Consultar», no al abrir el diálogo.
 *
 * @param currentPosition posición actual del usuario, o `null` si aún no hay ubicación.
 * @param mapPoint último punto tocado en el mapa, o `null` si no se ha tocado ninguno.
 */
@Composable
fun WeatherControls(
    currentPosition: WeatherPoint?,
    mapPoint: WeatherPoint?,
    modifier: Modifier = Modifier,
    client: WeatherClient = remember { WeatherClient() },
) {
    var showDialog by remember { mutableStateOf(false) }
    var target by remember { mutableStateOf(WeatherTarget.CURRENT_POSITION) }
    var state by remember { mutableStateOf<WeatherUiState>(WeatherUiState.Idle) }
    val scope = rememberCoroutineScope()

    Button(onClick = { showDialog = true }, modifier = modifier) {
        Text(stringResource(R.string.weather_button))
    }

    if (showDialog) {
        val selectedPoint = when (target) {
            WeatherTarget.CURRENT_POSITION -> currentPosition
            WeatherTarget.MAP_POINT -> mapPoint
        }
        WeatherDialog(
            target = target,
            onTargetChange = { target = it },
            currentPosition = currentPosition,
            mapPoint = mapPoint,
            state = state,
            canQuery = selectedPoint != null && state != WeatherUiState.Loading,
            onQuery = {
                val point = selectedPoint ?: return@WeatherDialog
                state = WeatherUiState.Loading
                scope.launch {
                    state = when (val result = client.fetch(point.latitude, point.longitude)) {
                        is WeatherResult.Success ->
                            WeatherUiState.Loaded(result.forecast, point, currentTimeText())
                        is WeatherResult.Failure -> WeatherUiState.Failed(result.error)
                    }
                }
            },
            onDismiss = { showDialog = false },
        )
    }
}

private fun currentTimeText(): String =
    java.text.SimpleDateFormat("HH:mm", Locale.US).format(java.util.Date())

@Composable
private fun WeatherDialog(
    target: WeatherTarget,
    onTargetChange: (WeatherTarget) -> Unit,
    currentPosition: WeatherPoint?,
    mapPoint: WeatherPoint?,
    state: WeatherUiState,
    canQuery: Boolean,
    onQuery: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = { Text(stringResource(R.string.weather_dialog_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.weather_location_title), style = MaterialTheme.typography.titleSmall)
                LocationOption(
                    selected = target == WeatherTarget.CURRENT_POSITION,
                    enabled = currentPosition != null,
                    label = stringResource(R.string.weather_location_current),
                    detail = currentPosition?.let { coordinates(it) }
                        ?: stringResource(R.string.weather_location_current_missing),
                    onSelect = { onTargetChange(WeatherTarget.CURRENT_POSITION) },
                )
                LocationOption(
                    selected = target == WeatherTarget.MAP_POINT,
                    enabled = mapPoint != null,
                    label = stringResource(R.string.weather_location_map),
                    detail = mapPoint?.let { coordinates(it) }
                        ?: stringResource(R.string.weather_location_map_missing),
                    onSelect = { onTargetChange(WeatherTarget.MAP_POINT) },
                )

                Button(onClick = onQuery, enabled = canQuery) {
                    Text(stringResource(R.string.weather_query))
                }

                when (state) {
                    WeatherUiState.Idle -> Unit
                    WeatherUiState.Loading -> Text(stringResource(R.string.weather_loading))
                    is WeatherUiState.Failed -> WeatherErrorMessage(state.error)
                    is WeatherUiState.Loaded -> WeatherResults(state.forecast, state.queriedPoint, state.queriedAt)
                }

                HorizontalDivider()
                WeatherCredit()
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) } },
    )
}

@Composable
private fun LocationOption(
    selected: Boolean,
    enabled: Boolean,
    label: String,
    detail: String,
    onSelect: () -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = onSelect, enabled = enabled)
        Column {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(detail, style = MaterialTheme.typography.bodySmall)
        }
    }
}

private fun coordinates(point: WeatherPoint): String =
    String.format(Locale.US, "%.5f, %.5f", point.latitude, point.longitude)

@Composable
private fun WeatherErrorMessage(error: WeatherError) {
    val (titleRes, detailRes) = when (error) {
        WeatherError.NO_CONNECTION -> R.string.weather_error_connection_title to R.string.weather_error_connection_detail
        WeatherError.SERVICE -> R.string.weather_error_service_title to R.string.weather_error_service_detail
        WeatherError.INVALID_RESPONSE -> R.string.weather_error_format_title to R.string.weather_error_format_detail
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            stringResource(titleRes),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.error,
        )
        Text(stringResource(detailRes), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun WeatherResults(forecast: WeatherForecast, queriedPoint: WeatherPoint, queriedAt: String) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                stringResource(R.string.weather_queried_at, queriedAt),
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                stringResource(R.string.weather_queried_point, coordinates(queriedPoint)),
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                stringResource(
                    R.string.weather_service_cell,
                    coordinates(WeatherPoint(forecast.latitude, forecast.longitude)),
                ),
                style = MaterialTheme.typography.bodySmall,
            )
        }

        Text(stringResource(R.string.weather_current_title), style = MaterialTheme.typography.titleSmall)
        CurrentSection(forecast.current)

        Text(stringResource(R.string.weather_hourly_title), style = MaterialTheme.typography.titleSmall)
        forecast.hourly.forEach { HourlyRow(it) }

        Text(stringResource(R.string.weather_daily_title), style = MaterialTheme.typography.titleSmall)
        forecast.daily.forEach { DailyRow(it) }
    }
}

@Composable
private fun skyText(code: Int?): String =
    WeatherCodes.describe(code) ?: stringResource(R.string.weather_sky_unknown)

@Composable
private fun valueText(value: Double?, unitRes: Int): String =
    if (value == null) stringResource(R.string.weather_no_data) else stringResource(unitRes, WeatherFormat.number(value))

@Composable
private fun CurrentSection(current: CurrentWeather) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            stringResource(R.string.weather_current_sky, skyText(current.weatherCode)),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            stringResource(R.string.weather_current_temperature, valueText(current.temperature, R.string.unit_celsius)),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            stringResource(R.string.weather_current_wind, valueText(current.windSpeed, R.string.unit_kmh)),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            stringResource(R.string.weather_current_precipitation, valueText(current.precipitation, R.string.unit_mm)),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun HourlyRow(hour: HourlyWeather) {
    val probability = hour.precipitationProbability?.let { stringResource(R.string.unit_percent, it) }
        ?: stringResource(R.string.weather_no_data)
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            stringResource(
                R.string.weather_hour_head,
                WeatherFormat.hour(hour.time),
                valueText(hour.temperature, R.string.unit_celsius),
                skyText(hour.weatherCode),
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            stringResource(
                R.string.weather_hour_detail,
                probability,
                valueText(hour.precipitation, R.string.unit_mm),
                valueText(hour.windSpeed, R.string.unit_kmh),
            ),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun DailyRow(day: DailyWeather) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.weather_day_head, WeatherFormat.day(day.date), skyText(day.weatherCode)),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            stringResource(
                R.string.weather_day_detail,
                valueText(day.temperatureMax, R.string.unit_celsius),
                valueText(day.temperatureMin, R.string.unit_celsius),
                valueText(day.precipitationSum, R.string.unit_mm),
                valueText(day.windSpeedMax, R.string.unit_kmh),
            ),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun WeatherCredit() {
    val linkStyle = TextLinkStyles(
        SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline),
    )
    val prefix = stringResource(R.string.weather_credit_prefix)
    val suffix = stringResource(R.string.weather_credit_suffix)
    Text(
        text = buildAnnotatedString {
            append(prefix)
            withLink(LinkAnnotation.Url(OPEN_METEO_URL, linkStyle)) { append(OPEN_METEO_NAME) }
            append(suffix)
        },
        style = MaterialTheme.typography.bodySmall,
    )
}

private const val OPEN_METEO_NAME = "Open-Meteo.com"
private const val OPEN_METEO_URL = "https://open-meteo.com/"
