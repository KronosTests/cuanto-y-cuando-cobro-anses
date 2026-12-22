import copy
import json
import tempfile
import unittest
from pathlib import Path

from actualizar_datos import (
    DOCS_JSON_PATH,
    ValidationError,
    cargar_calendario,
    cargar_json,
    confirmar_mes,
    guardar_y_sincronizar,
    proyectar_meses_ipc,
    sumar_meses,
    validar_datos,
)


class ActualizarDatosTest(unittest.TestCase):
    def setUp(self) -> None:
        self.datos_base = cargar_json(DOCS_JSON_PATH)

    def test_datos_iniciales_son_validos(self) -> None:
        validar_datos(self.datos_base)

    def test_proyeccion_ipc_calcula_mes_siguiente_sin_pisar_confirmado(self) -> None:
        datos = copy.deepcopy(self.datos_base)
        ultimo_mes = max(datos["meses"].keys())
        mes_objetivo = sumar_meses(ultimo_mes, 1)
        mes_ipc_prev = sumar_meses(mes_objetivo, -3)
        mes_ipc_act = sumar_meses(mes_objetivo, -2)

        serie_ipc = [
            (mes_ipc_prev, 1000.00),
            (mes_ipc_act, 1025.00),
        ]
        cambio = proyectar_meses_ipc(datos, serie_ipc)
        self.assertTrue(cambio)
        self.assertIn(mes_objetivo, datos["meses"])
        proyectado = datos["meses"][mes_objetivo]
        self.assertEqual(proyectado["estado"], "estimado_ipc")
        self.assertEqual(proyectado["porcentaje_aumento"], 2.5)
        self.assertEqual(proyectado["minima"], round(float(datos["meses"][ultimo_mes]["minima"]) * 1.025, 2))
        self.assertEqual(proyectado["puam"], round(proyectado["minima"] * 0.80, 2))

        confirmado_orig = copy.deepcopy(datos["meses"][ultimo_mes])
        serie_que_intenta_pisar = [
            (sumar_meses(ultimo_mes, -3), 950.00),
            (sumar_meses(ultimo_mes, -2), 1000.00),
        ]
        proyectar_meses_ipc(datos, serie_que_intenta_pisar)
        self.assertEqual(datos["meses"][ultimo_mes], confirmado_orig)

    def test_rechaza_puam_fuera_de_tolerancia(self) -> None:
        datos = copy.deepcopy(self.datos_base)
        datos["meses"]["2026-12"]["puam"] = 100000.00
        with self.assertRaises(ValidationError):
            validar_datos(datos)

    def test_rechaza_fechas_invalidas_o_digitos_incompletos(self) -> None:
        datos_fecha_mala = copy.deepcopy(self.datos_base)
        datos_fecha_mala["calendario"]["2026-12"]["minima"]["0"] = "2026-02-30"
        with self.assertRaises(ValidationError):
            validar_datos(datos_fecha_mala)

        datos_digito_faltante = copy.deepcopy(self.datos_base)
        del datos_digito_faltante["calendario"]["2026-12"]["pnc"]["9"]
        with self.assertRaises(ValidationError):
            validar_datos(datos_digito_faltante)

    def test_confirmar_mes_y_cargar_calendario_en_archivos_temporales(self) -> None:
        datos = copy.deepcopy(self.datos_base)
        confirmar_mes(
            datos=datos,
            mes="2027-01",
            minima=465000.00,
            porcentaje=2.47,
            bono=70000.00,
            norma="Resolución ANSES 01/2027",
            aguinaldo=False,
        )
        self.assertEqual(datos["meses"]["2027-01"]["estado"], "confirmado")
        self.assertEqual(datos["meses"]["2027-01"]["puam"], 372000.00)

        with tempfile.TemporaryDirectory() as tmp:
            tmp_path = Path(tmp)
            cal_path = tmp_path / "cal_2027.json"
            cal_payload = {
                "2027-01": copy.deepcopy(datos["calendario"]["2026-12"])
            }
            for grupo in ("minima", "mayores", "pnc"):
                for d in range(10):
                    cal_payload["2027-01"][grupo][str(d)] = f"2027-01-{10 + d:02d}"
            cal_path.write_text(json.dumps(cal_payload), encoding="utf-8")

            cargar_calendario(datos, cal_path)
            self.assertTrue(datos["calendario"]["2027-01"]["fechas_verificadas"])

            docs_out = tmp_path / "docs" / "datos_anses.json"
            assets_out = tmp_path / "assets" / "datos_anses.json"
            guardar_y_sincronizar(datos, docs_path=docs_out, assets_path=assets_out)
            self.assertEqual(docs_out.read_text(encoding="utf-8"), assets_out.read_text(encoding="utf-8"))


if __name__ == "__main__":
    unittest.main()
