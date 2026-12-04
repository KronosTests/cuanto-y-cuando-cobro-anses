import argparse
import datetime
import json
import re
import shutil
import sys
import urllib.error
import urllib.request
from pathlib import Path

IPC_SERIES_ID = "148.3_INIVELNAL_DICI_M_26"
SERIES_API_URL = f"https://apis.datos.gob.ar/series/api/series/?ids={IPC_SERIES_ID}&limit=24&sort=desc&format=json"

ROOT_DIR = Path(__file__).resolve().parent.parent
DOCS_JSON_PATH = ROOT_DIR / "docs" / "datos_anses.json"
ASSETS_JSON_PATH = ROOT_DIR / "android-app" / "app" / "src" / "main" / "assets" / "datos_anses.json"

DIGITOS_ESPERADOS = {str(i) for i in range(10)}
GRUPOS_CALENDARIO = ("minima", "mayores", "pnc")
MES_REGEX = re.compile(r"^\d{4}-(0[1-9]|1[0-2])$")
PUAM_TOLERANCIA_PESOS = 5.0


class ValidationError(ValueError):
    pass


def sumar_meses(ym: str, delta: int) -> str:
    anio, mes = map(int, ym.split("-"))
    total_meses = anio * 12 + (mes - 1) + delta
    nuevo_anio, nuevo_mes_0 = divmod(total_meses, 12)
    return f"{nuevo_anio:04d}-{nuevo_mes_0 + 1:02d}"


def validar_datos(datos: dict) -> None:
    if not isinstance(datos, dict):
        raise ValidationError("El JSON raíz debe ser un objeto.")

    for campo in ("schema_version", "ultima_actualizacion", "fuentes_oficiales", "meses", "calendario"):
        if campo not in datos:
            raise ValidationError(f"Falta el campo obligatorio '{campo}'.")

    if not isinstance(datos["meses"], dict) or not datos["meses"]:
        raise ValidationError("El campo 'meses' debe ser un objeto no vacío.")

    campos_mes = (
        "porcentaje_aumento",
        "minima",
        "puam",
        "pnc_factor_sobre_minima",
        "maxima",
        "bono_monto",
        "bono_tope_haber",
        "incluye_aguinaldo",
        "estado",
        "norma",
    )

    for mes_clave, mes_data in datos["meses"].items():
        if not MES_REGEX.match(mes_clave):
            raise ValidationError(f"Clave de mes inválida: '{mes_clave}'.")
        if not isinstance(mes_data, dict):
            raise ValidationError(f"Los datos del mes '{mes_clave}' deben ser un objeto.")
        for campo in campos_mes:
            if campo not in mes_data:
                raise ValidationError(f"Falta '{campo}' en el mes '{mes_clave}'.")

        minima = float(mes_data["minima"])
        puam = float(mes_data["puam"])
        maxima = float(mes_data["maxima"])
        if minima <= 0 or maxima <= minima:
            raise ValidationError(f"Montos inválidos en '{mes_clave}': minima={minima}, maxima={maxima}.")

        puam_esperada = minima * 0.80
        if abs(puam - puam_esperada) > PUAM_TOLERANCIA_PESOS:
            raise ValidationError(
                f"PUAM fuera de tolerancia en '{mes_clave}': {puam:.2f} vs esperado {puam_esperada:.2f} (±{PUAM_TOLERANCIA_PESOS})."
            )

        if mes_data["estado"] not in ("confirmado", "estimado_ipc"):
            raise ValidationError(f"Estado inválido en '{mes_clave}': {mes_data['estado']}.")

    if not isinstance(datos["calendario"], dict):
        raise ValidationError("El campo 'calendario' debe ser un objeto.")

    for mes_clave, cal_data in datos["calendario"].items():
        if not MES_REGEX.match(mes_clave):
            raise ValidationError(f"Clave de calendario inválida: '{mes_clave}'.")
        if not isinstance(cal_data, dict):
            raise ValidationError(f"El calendario de '{mes_clave}' debe ser un objeto.")
        if "fechas_verificadas" not in cal_data or not isinstance(cal_data["fechas_verificadas"], bool):
            raise ValidationError(f"Falta booleano 'fechas_verificadas' en calendario '{mes_clave}'.")

        for grupo in GRUPOS_CALENDARIO:
            if grupo not in cal_data or not isinstance(cal_data[grupo], dict):
                raise ValidationError(f"Falta el grupo '{grupo}' en calendario '{mes_clave}'.")
            claves_digitos = set(cal_data[grupo].keys())
            if claves_digitos != DIGITOS_ESPERADOS:
                faltantes = sorted(DIGITOS_ESPERADOS - claves_digitos)
                sobrantes = sorted(claves_digitos - DIGITOS_ESPERADOS)
                raise ValidationError(
                    f"Dígitos incompletos en calendario '{mes_clave}.{grupo}': faltan {faltantes}, sobran {sobrantes}."
                )
            for digito, fecha_str in cal_data[grupo].items():
                if not isinstance(fecha_str, str):
                    raise ValidationError(f"Fecha no textual en '{mes_clave}.{grupo}.{digito}'.")
                try:
                    datetime.date.fromisoformat(fecha_str)
                except ValueError as exc:
                    raise ValidationError(
                        f"Fecha ISO inválida en '{mes_clave}.{grupo}.{digito}': '{fecha_str}'."
                    ) from exc


def cargar_json(ruta: Path) -> dict:
    with ruta.open("r", encoding="utf-8") as archivo:
        return json.load(archivo)


def guardar_y_sincronizar(datos: dict, docs_path: Path = DOCS_JSON_PATH, assets_path: Path = ASSETS_JSON_PATH) -> None:
    validar_datos(datos)
    datos["ultima_actualizacion"] = datetime.date.today().isoformat()
    docs_path.parent.mkdir(parents=True, exist_ok=True)
    contenido = json.dumps(datos, ensure_ascii=False, indent=2) + "\n"
    docs_path.write_text(contenido, encoding="utf-8")
    if assets_path is not None:
        assets_path.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(docs_path, assets_path)


def consultar_ipc_oficial(url: str = SERIES_API_URL, timeout: int = 15) -> list[tuple[str, float]]:
    req = urllib.request.Request(url, headers={"User-Agent": "cuanto-cobro-anses-updater/1.0"})
    with urllib.request.urlopen(req, timeout=timeout) as resp:
        payload = json.loads(resp.read().decode("utf-8"))
    filas = payload.get("data", [])
    serie = []
    for fila in filas:
        if not isinstance(fila, list) or len(fila) < 2 or fila[1] is None:
            continue
        fecha_iso = str(fila[0])[:7]
        if MES_REGEX.match(fecha_iso):
            serie.append((fecha_iso, float(fila[1])))
    serie.sort(key=lambda item: item[0])
    return serie


def proyectar_meses_ipc(datos: dict, serie_ipc: list[tuple[str, float]]) -> bool:
    if len(serie_ipc) < 2:
        return False

    ipc_por_mes = dict(serie_ipc)
    meses_ordenados_ipc = sorted(ipc_por_mes.keys())
    hubo_cambios = False

    for idx in range(1, len(meses_ordenados_ipc)):
        mes_ipc_actual = meses_ordenados_ipc[idx]
        mes_ipc_anterior = meses_ordenados_ipc[idx - 1]
        if sumar_meses(mes_ipc_anterior, 1) != mes_ipc_actual:
            continue

        mes_objetivo = sumar_meses(mes_ipc_actual, 2)
        mes_base = sumar_meses(mes_objetivo, -1)
        if mes_base not in datos["meses"]:
            continue

        existente = datos["meses"].get(mes_objetivo)
        if existente is not None and existente.get("estado") == "confirmado":
            continue

        porcentaje = round((ipc_por_mes[mes_ipc_actual] / ipc_por_mes[mes_ipc_anterior] - 1.0) * 100.0, 2)
        base = datos["meses"][mes_base]
        factor = 1.0 + porcentaje / 100.0

        minima_est = round(float(base["minima"]) * factor, 2)
        puam_est = round(minima_est * 0.80, 2)
        maxima_est = round(float(base["maxima"]) * factor, 2)
        bono_monto = float(base["bono_monto"])
        bono_tope = round(minima_est + bono_monto, 2) if bono_monto > 0 else round(minima_est, 2)
        incluye_aguinaldo = mes_objetivo.endswith("-06") or mes_objetivo.endswith("-12")

        nuevo_mes = {
            "porcentaje_aumento": porcentaje,
            "minima": minima_est,
            "puam": puam_est,
            "pnc_factor_sobre_minima": float(base["pnc_factor_sobre_minima"]),
            "maxima": maxima_est,
            "bono_monto": bono_monto,
            "bono_tope_haber": bono_tope,
            "incluye_aguinaldo": incluye_aguinaldo,
            "estado": "estimado_ipc",
            "norma": f"Estimado por IPC INDEC ({mes_ipc_actual}: {porcentaje:.2f}%)",
        }

        if existente != nuevo_mes:
            datos["meses"][mes_objetivo] = nuevo_mes
            hubo_cambios = True

    return hubo_cambios


def confirmar_mes(
    datos: dict,
    mes: str,
    minima: float,
    porcentaje: float,
    bono: float,
    norma: str,
    aguinaldo: bool = False,
    maxima: float | None = None,
) -> None:
    if not MES_REGEX.match(mes):
        raise ValidationError(f"Mes inválido: '{mes}'. Usá YYYY-MM.")

    if maxima is None:
        mes_anterior = sumar_meses(mes, -1)
        if mes_anterior in datos["meses"]:
            maxima = round(float(datos["meses"][mes_anterior]["maxima"]) * (1.0 + porcentaje / 100.0), 2)
        else:
            raise ValidationError("Debe especificar --maxima cuando no existe el mes anterior en el JSON.")

    puam = round(minima * 0.80, 2)
    bono_tope = round(minima + bono, 2) if bono > 0 else round(minima, 2)

    datos["meses"][mes] = {
        "porcentaje_aumento": round(porcentaje, 2),
        "minima": round(minima, 2),
        "puam": puam,
        "pnc_factor_sobre_minima": 0.70,
        "maxima": round(maxima, 2),
        "bono_monto": round(bono, 2),
        "bono_tope_haber": bono_tope,
        "incluye_aguinaldo": aguinaldo,
        "estado": "confirmado",
        "norma": norma,
    }


def cargar_calendario(datos: dict, ruta_calendario: Path) -> None:
    nuevo = cargar_json(ruta_calendario)
    origen = nuevo.get("calendario", nuevo)
    if not isinstance(origen, dict) or not origen:
        raise ValidationError("El archivo de calendario no contiene meses válidos.")

    for mes, contenido in origen.items():
        if not MES_REGEX.match(mes):
            raise ValidationError(f"Mes inválido en calendario importado: '{mes}'.")
        if not isinstance(contenido, dict):
            raise ValidationError(f"Contenido inválido para '{mes}'.")
        entrada = dict(contenido)
        entrada["fechas_verificadas"] = True
        datos["calendario"][mes] = entrada


def construir_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(description="Actualizador y validador de datos_anses.json")
    parser.add_argument("--solo-validar", action="store_true", help="Valida el JSON sin modificar archivos.")
    parser.add_argument("--confirmar-mes", metavar="YYYY-MM", help="Mes a confirmar manualmente.")
    parser.add_argument("--minima", type=float, help="Haber mínimo confirmado.")
    parser.add_argument("--porcentaje", type=float, help="Porcentaje de aumento confirmado.")
    parser.add_argument("--bono", type=float, default=0.0, help="Monto del bono extraordinario.")
    parser.add_argument("--norma", type=str, help="Resolución o norma oficial.")
    parser.add_argument("--aguinaldo", action="store_true", help="Marca incluye_aguinaldo=true.")
    parser.add_argument("--maxima", type=float, default=None, help="Haber máximo confirmado (opcional).")
    parser.add_argument("--cargar-calendario", type=Path, metavar="RUTA_JSON", help="Archivo JSON con fechas oficiales.")
    return parser


def main(argv: list[str] | None = None) -> int:
    parser = construir_parser()
    args = parser.parse_args(argv)

    try:
        datos = cargar_json(DOCS_JSON_PATH)
        validar_datos(datos)
    except Exception as exc:
        print(f"Error al leer o validar {DOCS_JSON_PATH}: {exc}", file=sys.stderr)
        return 1

    if args.solo_validar:
        print("Validación exitosa: docs/datos_anses.json es válido.")
        return 0

    try:
        if args.confirmar_mes:
            if args.minima is None or args.porcentaje is None or not args.norma:
                print("Error: --confirmar-mes requiere --minima, --porcentaje y --norma.", file=sys.stderr)
                return 2
            confirmar_mes(
                datos=datos,
                mes=args.confirmar_mes,
                minima=args.minima,
                porcentaje=args.porcentaje,
                bono=args.bono,
                norma=args.norma,
                aguinaldo=args.aguinaldo,
                maxima=args.maxima,
            )
            guardar_y_sincronizar(datos)
            print(f"Mes {args.confirmar_mes} confirmado y sincronizado.")
            return 0

        if args.cargar_calendario:
            cargar_calendario(datos, args.cargar_calendario)
            guardar_y_sincronizar(datos)
            print(f"Calendario importado desde {args.cargar_calendario} y sincronizado.")
            return 0

        try:
            serie_ipc = consultar_ipc_oficial()
        except (urllib.error.URLError, TimeoutError, json.JSONDecodeError, ValueError) as exc:
            print(f"No se pudo consultar la API de IPC ({IPC_SERIES_ID}): {exc}", file=sys.stderr)
            return 1

        if proyectar_meses_ipc(datos, serie_ipc):
            guardar_y_sincronizar(datos)
            print("Se proyectaron nuevos meses por IPC y se sincronizaron los archivos.")
        else:
            print("Sin novedades proyectables por IPC. No se realizaron cambios.")
        return 0

    except ValidationError as exc:
        print(f"Validación fallida (no se sobrescribió ningún archivo): {exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())
