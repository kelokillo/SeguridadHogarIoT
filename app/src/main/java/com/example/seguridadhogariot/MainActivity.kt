
package com.example.seguridadhogariot

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.*


// 1. CAPA DE SEGURIDAD (ISO 27400 - Hash SHA-256 de credenciales)

object SecurityUtils {
    fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }
}


// 2. CAPA DE ALMACENAMIENTO OFFLINE (SQLite nativo - Historial de Eventos)

data class EventoAlarma(val id: Int, val estado: String, val fechaHora: String)

class AlarmaDbHelper(context: Context) : SQLiteOpenHelper(context, "SeguridadIoT.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE historial (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                estado TEXT NOT NULL,
                fecha_hora TEXT NOT NULL
            )
        """.trimIndent())
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS historial")
        onCreate(db)
    }

    fun registrarEvento(estado: String) {
        val sdf = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault())
        val valores = ContentValues().apply {
            put("estado", estado)
            put("fecha_hora", sdf.format(Date()))
        }
        writableDatabase.insert("historial", null, valores)
    }

    fun obtenerHistorial(): List<EventoAlarma> {
        val lista = mutableListOf<EventoAlarma>()
        val cursor = readableDatabase.rawQuery(
            "SELECT id, estado, fecha_hora FROM historial ORDER BY id DESC LIMIT 30",
            null
        )
        cursor.use {
            while (it.moveToNext()) {
                lista.add(EventoAlarma(it.getInt(0), it.getString(1), it.getString(2)))
            }
        }
        return lista
    }
}


// 3. CAPA DE COMUNICACIÓN HTTP CON ESP32 (192.168.4.1)

object Esp32Client {
    private const val BASE_URL = "http://192.168.4.1"

    suspend fun getEstado(): String? = withContext(Dispatchers.IO) {
        try {
            val conn = (URL("$BASE_URL/estado").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 1000
                readTimeout = 1000
            }
            if (conn.responseCode == 200) {
                conn.inputStream.bufferedReader().use { it.readText().trim() }
            } else null
        } catch (e: Exception) {
            null
        }
    }

    suspend fun enviarClave(pin: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val conn = (URL("$BASE_URL/clave?c=$pin").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 1500
                readTimeout = 1500
            }
            conn.responseCode == 200
        } catch (e: Exception) {
            false
        }
    }

    suspend fun rearmar(): Boolean = withContext(Dispatchers.IO) {
        try {
            val conn = (URL("$BASE_URL/rearmar").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 1500
                readTimeout = 1500
            }
            conn.responseCode == 200
        } catch (e: Exception) {
            false
        }
    }
}


// 4. INTERFAZ DE USUARIO (JETPACK COMPOSE)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF121212)) {
                    var autenticado by remember { mutableStateOf(false) }

                    if (!autenticado) {
                        PantallaLogin(onLoginExitoso = { autenticado = true })
                    } else {
                        PantallaControlAlarma(onCerrarSesion = { autenticado = false })
                    }
                }
            }
        }
    }
}

@Composable
fun PantallaLogin(onLoginExitoso: () -> Unit) {
    var usuario by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf("") }

    val userValido = "admin"
    val hashValido = SecurityUtils.sha256("1234")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Seguridad Hogar IoT", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Text("Acceso Protegido ISO 27400", fontSize = 14.sp, color = Color.Gray)
        Spacer(modifier = Modifier.height(24.dp))

        OutlinedTextField(
            value = usuario,
            onValueChange = { usuario = it },
            label = { Text("Usuario (admin)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Contraseña (1234)") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        if (errorMsg.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(errorMsg, color = Color(0xFFEF5350), fontSize = 14.sp)
        }

        Spacer(modifier = Modifier.height(20.dp))

        Button(
            onClick = {
                if (usuario.trim() == userValido && SecurityUtils.sha256(password) == hashValido) {
                    errorMsg = ""
                    onLoginExitoso()
                } else {
                    errorMsg = "Credenciales incorrectas"
                }
            },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(10.dp)
        ) {
            Text("Iniciar Sesión", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun PantallaControlAlarma(onCerrarSesion: () -> Unit) {
    val context = LocalContext.current
    val dbHelper = remember { AlarmaDbHelper(context) }
    val scope = rememberCoroutineScope()

    var estadoAlarma by remember { mutableStateOf("CONECTANDO...") }
    var conectadoEsp by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    var mensajeFeedback by remember { mutableStateOf("") }
    var historial by remember { mutableStateOf(dbHelper.obtenerHistorial()) }
    var ultimoEstadoRegistrado by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        while (true) {
            val nuevoEstado = Esp32Client.getEstado()
            if (nuevoEstado != null) {
                conectadoEsp = true
                estadoAlarma = nuevoEstado

                if (nuevoEstado != ultimoEstadoRegistrado) {
                    ultimoEstadoRegistrado = nuevoEstado
                    dbHelper.registrarEvento(nuevoEstado)
                    historial = dbHelper.obtenerHistorial()
                }
            } else {
                conectadoEsp = false
                estadoAlarma = "DESCONECTADO (Reconectando...)"
            }
            delay(800)
        }
    }

    val colorPanel = when (estadoAlarma) {
        "ARMADO" -> Color(0xFF1B5E20)
        "ALERTA_10S" -> Color(0xFFE65100)
        "ALARMA_SONANDO" -> Color(0xFFB71C1C)
        "DESARMADO" -> Color(0xFF37474F)
        else -> Color(0xFF424242)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Panel Alarma IoT", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
            TextButton(onClick = onCerrarSesion) {
                Text("Salir", color = Color(0xFF90CAF9))
            }
        }

        Text(
            text = if (conectadoEsp) "● Conectado a Alarma_Casa (192.168.4.1)" else "○ Sin conexión Wi-Fi con ESP32",
            color = if (conectadoEsp) Color(0xFF66BB6A) else Color(0xFFFFA726),
            fontSize = 13.sp
        )

        Spacer(modifier = Modifier.height(12.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(colorPanel, RoundedCornerShape(12.dp))
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = estadoAlarma.replace("_", " "),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        OutlinedTextField(
            value = pinInput,
            onValueChange = { if (it.length <= 4 && it.all { c -> c.isDigit() }) pinInput = it },
            label = { Text("Clave de seguridad (4 dígitos)") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(10.dp))

        Button(
            onClick = {
                if (pinInput.length == 4) {
                    val pinAEnviar = pinInput
                    pinInput = ""
                    scope.launch {
                        val ok = Esp32Client.enviarClave(pinAEnviar)
                        mensajeFeedback = if (ok) "Clave enviada al dispositivo" else "Error de envío: sin conexión"
                    }
                } else {
                    mensajeFeedback = "Ingresa los 4 dígitos"
                }
            },
            modifier = Modifier.fillMaxWidth().height(48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2979FF)),
            shape = RoundedCornerShape(8.dp)
        ) {
            Text("Ingresar Clave", fontWeight = FontWeight.Bold, color = Color.White)
        }

        Spacer(modifier = Modifier.height(8.dp))

        Button(
            onClick = {
                scope.launch {
                    val ok = Esp32Client.rearmar()
                    mensajeFeedback = if (ok) "Comando REARMAR enviado" else "Error de envío: sin conexión"
                }
            },
            modifier = Modifier.fillMaxWidth().height(48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4CAF50)),
            shape = RoundedCornerShape(8.dp)
        ) {
            Text("Activar / Rearmar Alarma", fontWeight = FontWeight.Bold, color = Color.White)
        }

        if (mensajeFeedback.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(mensajeFeedback, fontSize = 13.sp, color = Color.LightGray)
        }

        Spacer(modifier = Modifier.height(16.dp))
        HorizontalDivider(color = Color.DarkGray)
        Spacer(modifier = Modifier.height(8.dp))

        Text(
            "Historial Local de Eventos (SQLite Offline)",
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            modifier = Modifier.align(Alignment.Start)
        )
        Spacer(modifier = Modifier.height(6.dp))

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(historial) { evento ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .background(Color(0xFF1E1E1E), RoundedCornerShape(6.dp))
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(evento.estado, color = Color.White, fontWeight = FontWeight.Medium, fontSize = 13.sp)
                    Text(evento.fechaHora, color = Color.Gray, fontSize = 12.sp)
                }
            }
        }
    }
}