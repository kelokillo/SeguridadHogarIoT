# Seguridad Hogar IoT - Aplicación Móvil Android + ESP32

**Asignatura:** Aplicaciones Móviles para IoT (TI3V42) — INACAP Sede Temuco  
**Estudiante:** Kalfukoyam Treuquil Calfumil, Sebastián Valderrama Concha  
**Tecnologías:** Android Studio, Kotlin, Jetpack Compose, SQLite, ESP32 (Wi-Fi Access Point + Comunicación Serial UART)

---

## 1. Problemática y Funcionalidades Clave (Criterios 2.1.1.1 – 2.1.1.2)
* **Problemática:** Los sistemas de alarma domiciliaria tradicionales carecen de monitoreo remoto inmediato en tiempo real, historial local de eventos ante cortes de red y control de acceso autenticado desde dispositivos móviles.
* **Dispositivos conectados:** Smartphone Android (cliente móvil) + Módulo Wi-Fi ESP32 (servidor HTTP local / puente serial) + Microcontrolador Arduino con sensores de intrusión y actuadores sonoros/visuales.
* **Funcionalidades principales:**
  * Autenticación local segura de usuarios mediante credenciales cifradas.
  * Monitoreo en tiempo real del estado de la alarma (`ARMADO`, `DESARMADO`, `ALERTA_10S`, `ALARMA_SONANDO`).
  * Envío remoto de PIN de seguridad de 4 dígitos y comando de activación/rearme.
  * Registro persistente de eventos con fecha y hora en base de datos local SQLite (modo offline).

## 2. Selección de Herramientas y Comunicación Inalámbrica (Criterios 2.1.1.3, 2.1.2.5, 3.1.4.29)
* **Entorno de desarrollo:** Android Studio con **Kotlin** y **Jetpack Compose** (estándar oficial de Google para interfaces declarativas modernas), asegurando compatibilidad multi-versión (desde Android 8.0 / API 26 hasta Android 15+ / API 35+) y soporte para arquitecturas ARM64 y x86_64.
* **Método de comunicación seleccionado:** **Wi-Fi en modo Access Point local (`192.168.4.1`) sobre HTTP**.
  * *Distancia:* Mayor alcance y penetración a través de muros interiores (30–50 m) frente a Bluetooth clásico/BLE (10 m).
  * *Estabilidad y autonomía:* No depende de conexión a Internet ni servidores cloud externos (a diferencia de MQTT público), evitando latencia y puntos únicos de falla ante caídas del proveedor ISP.
  * *Consumo energético:* Peticiones HTTP ligeras de texto plano cada 800 ms en hilos secundarios (`Dispatchers.IO`) y interfaz con tema oscuro nativo (`darkColorScheme()`) para reducir el consumo de pantalla y batería.

## 3. Flujo de Comunicación Serial y Reconexión (Criterios 3.1.1.18 – 3.1.3.24)
* **Arquitectura bidireccional:** La app Android envía peticiones HTTP (`GET /estado`, `GET /clave?c=XXXX`, `GET /rearmar`) al ESP32, el cual traduce estas tramas mediante **comunicación serial UART** hacia/desde el microcontrolador principal para validar claves y leer sensores.
* **Reconexión automática:** Implementada mediante corrutinas (`LaunchedEffect`) que detectan pérdida de respuesta (`timeout` de 1000 ms) y reintentan automáticamente cada 800 ms sin bloquear el hilo principal de la interfaz.

## 4. Seguridad ISO/IEC 27400 y Continuidad Operativa (Criterios 2.1.3.9 – 2.1.3.10, 3.1.1.19, 3.1.4.26 – 3.1.4.28)
* **Cifrado de credenciales:** Las contraseñas no se almacenan ni comparan en texto plano; se aplica función hash criptográfica **SHA-256** (`SecurityUtils.sha256`).
* **Principio de mínimo privilegio:** `AndroidManifest.xml` declara únicamente los permisos estrictamente necesarios (`INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`) y deshabilita respaldos no cifrados (`android:allowBackup="false"`).
* **Almacenamiento offline y plan de contingencia:** Ante pérdida de conexión Wi-Fi con el ESP32, la app mantiene operativos los registros históricos mediante **SQLite nativo** (`AlarmaDbHelper`) y el microcontrolador conserva su operación autónoma local sin interrumpir la detección de intrusos.

---

## Instalación y Pruebas (Criterio 2.1.3.11)
1. Abrir el proyecto en **Android Studio** y compilar `app-debug.apk` (o instalar directamente en dispositivo Android).
2. Iniciar sesión con las credenciales de prueba:
   * **Usuario:** `admin`
   * **Contraseña:** `1234`
3. Conectar el teléfono a la red Wi-Fi `Alarma_Casa` (`192.168.4.1`) para sincronizar estados y comandos en vivo con el hardware.
