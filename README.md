# Cuándo y Cuánto Cobro (Jubilados ANSES)

Aplicación Android nativa (Jetpack Compose + Material 3) con widget de pantalla de inicio (Jetpack Glance) para jubilados y pensionados de ANSES (Argentina), diseñada con alto contraste, tipografía grande y funcionamiento **100% offline-first** sin login ni servidores pagos.

> **Importante — Configuración inicial del repositorio:**
> Antes de compilar la versión final para distribuir, editá la constante `AppConfig.REMOTE_JSON_URL` en [`AppConfig.kt`](android-app/app/src/main/java/com/cuantocobro/anses/AppConfig.kt) reemplazando `TU_USUARIO/TU_REPO` por tu usuario y nombre de repositorio en GitHub:
> ```kotlin
> const val REMOTE_JSON_URL = "https://TU_USUARIO.github.io/TU_REPO/datos_anses.json"
> ```
> Si querés subir el proyecto a una cuenta secundaria sin usar tu cuenta principal logueada, completá tus datos en `github_credentials.env` (archivo ignorado por Git).

---

## 1. Activar GitHub Pages en `/docs` (Fuente de datos gratuita)

1. Subí este repositorio a GitHub.
2. En tu repositorio, andá a **Settings → Pages**.
3. En **Build and deployment → Source**, elegí **Deploy from a branch**.
4. En **Branch**, seleccioná `main` y la carpeta **`/docs`**, y guardá con **Save**.
5. En ~1 minuto el JSON quedará publicado gratis en:
   `https://TU_USUARIO.github.io/TU_REPO/datos_anses.json`

---

## 2. Descargar el APK desde GitHub Actions

1. En tu repositorio de GitHub, abrí la pestaña **Actions**.
2. Seleccioná el workflow **Build Android APK** (se ejecuta automáticamente en cada `push` a `main` o manualmente con **Run workflow**).
3. Entrá a la última ejecución exitosa y bajá hasta la sección **Artifacts**.
4. Descargá **`cobro-jubilados-debug-apk`**, descomprimí el `.zip` e instalá el APK en tu teléfono Android (8.0 o superior).

---

## 3. Actualizar datos y cargar calendarios oficiales (CLI Python)

El archivo [`docs/datos_anses.json`](docs/datos_anses.json) es la única fuente de verdad. Cada vez que se modifica mediante el script, se valida estrictamente y se copia automáticamente a `android-app/app/src/main/assets/datos_anses.json`.

### Proyección automática por IPC (INDEC)
Consulta la API de Series de Tiempo de `datos.gob.ar` (rezago de 2 meses) y proyecta meses futuros sin sobrescribir meses ya confirmados:
```bash
python scripts/actualizar_datos.py
```

### Confirmar un mes oficial
Cuando ANSES publica la resolución mensual en el Boletín Oficial:
```bash
python scripts/actualizar_datos.py --confirmar-mes 2027-01 --minima 465141.62 --porcentaje 2.50 --bono 70000 --norma "Resolución ANSES XX/2027"
```
Agregá `--aguinaldo` en junio o diciembre, y `--maxima VALOR` si querés fijar el haber máximo explícitamente.

### Cargar calendarios oficiales anuales (Res. 349/2025 para 2026 y Res. 329/2026 para 2027)
Prepará un archivo JSON con los meses a incorporar (cubriendo los 10 dígitos `"0"` a `"9"` en `minima`, `mayores` y `pnc` con fechas `YYYY-MM-DD`) y ejecutá:
```bash
python scripts/actualizar_datos.py --cargar-calendario ruta/al/calendario_oficial.json
```
Esto marca automáticamente `"fechas_verificadas": true` en cada mes cargado.

### Solo validar el JSON y correr tests
```bash
python scripts/actualizar_datos.py --solo-validar
python -m unittest discover -s scripts -p "test_*.py" -v
```

---

## Aviso legal

Aplicación independiente. No está afiliada, asociada ni avalada por ANSES ni por ningún organismo estatal. Los montos y fechas son informativos y se basan en fuentes públicas oficiales (Calendario de Pagos ANSES y Boletín Oficial de la República Argentina).
