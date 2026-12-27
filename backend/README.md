# Royal Shield Backend 2.0 — Node.js / Express

Backend Node.js/Express para la app Royal Shield.

## Endpoints

| Método | Endpoint | Descripción |
| :--- | :--- | :--- |
| **GET** | `/api/phone/check?number=...` | Verifica reputación de teléfono |
| **POST** | `/api/sos/alert` | Envía alerta SOS |
| **GET** | `/api/threats?lat=...&lng=...` | Datos simulados de amenazas en mapa |
| **GET** | `/api/courses` | Lista de cursos de ciberseguridad |
| **GET** | `/api/system/status` | Estado operativo del sistema |
| **GET** | `/api/loyalty/status` | Puntos y nivel del usuario |
| **POST** | `/api/loyalty/points` | Añadir puntos por acciones |
| **POST** | `/api/scan/url` | Escanear URL con VirusTotal (Proxy) |

## Despliegue en Render

1. Crea un **Web Service** en Render.
2. Conecta tu repositorio.
3. Configura:
    * **Root Directory**: `backend` (Importante si está en subcarpeta)
    * **Build Command**: `npm ci --omit=dev` (Node 22 o posterior)
    * **Start Command**: `node server.js`
4. Agrega **Environment Variables**:
    * `VIRUSTOTAL_API_KEY`: Tu clave real (No hardcodeada en la app)
    * Configura Firebase Admin y AWS según la sección SOS.

## SOS por AWS End User Messaging SMS

- Usa el proyecto de Firebase de Android mediante credenciales predeterminadas de servidor o `FIREBASE_SERVICE_ACCOUNT_JSON`. Guarda los secretos solo en el servidor.
- Configura `AWS_REGION` y `SOS_ORIGINATION_IDENTITY` con una identidad habilitada en esa región para los países de destino. Usa un rol de AWS limitado al envío o credenciales de ejecución protegidas. `SOS_CONFIGURATION_SET` permite asociar un conjunto de eventos ya creado.
- Comprueba el registro del remitente, consentimiento, destinos de prueba, cuota y límites de gasto antes del uso real. En sandbox usa solo números verificados con autorización. No uses este canal como sustituto de los servicios de emergencia.
- Comprueba que la URL HTTPS de Android (`API_BASE_URL`, sin sufijo de ruta) sirve este backend Express. Coordina la actualización de los clientes antiguos que carecen de autenticación y UUID.
- `POST /api/sos/alert` exige un token ID de Firebase en Authorization Bearer, un incidentId UUID común a la alerta, contacts con un solo número internacional por solicitud, type opcional y location opcional con lat y lng. No envíes nombres de la agenda. El servidor descarta texto libre.
- HTTP 202 indica aceptación del proveedor, sin confirmar entrega. Si el resultado es incierto, no repetir automáticamente. Los duplicados se controlan durante 15 minutos por proceso, usuario, alerta y destinatario. Usa almacenamiento compartido antes de escalar a varias instancias. El límite por cuenta es de 20 solicitudes por 15 minutos, además del límite general.
- Ejecuta `node --test routes/sos.test.js` para probar el contrato local con Firebase y SMS simulados. No se envían mensajes reales.

## Ejecutar Localmente

```bash
cd backend
npm install
npm start
```
