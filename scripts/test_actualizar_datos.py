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
    validar_datos,
)


class ActualizarDatosTest(unittest.TestCase):
    def setUp(self) -> None:
        self.datos_base = cargar_json(DOCS_JSON_PATH)

    def test_datos_iniciales_son_validos(self) -> None:
        validar_datos(self.datos_base)

    def test_proyeccion_ipc_calcula_mes_siguiente_sin_pisar_confirmado(self) -> None:
        datos = copy.deepcopy(self.datos_base)
        serie_ipc = [
            ("2026-10", 1000.00),
            ("2026-11", 1025.00),
        ]
        cambio = proyectar_meses_ipc(datos, serie_ipc)
        self.assertTrue(cambio)
        self.assertIn("2027-01", datos["meses"])
        enero = datos["meses"]["2027-01"]
        self.assertEqual(enero["estado"], "estimado_ipc")
        self.assertEqual(enero["porcentaje_aumento"], 2.5)
        self.assertEqual(enero["minima"], round(453796.70 * 1.025, 2))
        self.assertEqual(enero["puam"], round(enero["minima"] * 0.80, 2))
        self.assertFalse(enero["incluye_aguinaldo"])

        confirmado_dic = copy.deepcopy(datos["meses"]["2026-12"])
        serie_que_intenta_pisar = [
            ("2026-09", 950.00),
            ("2026-10", 1000.00),
            ("2026-11", 1025.00),
        ]
        proyectar_meses_ipc(datos, serie_que_intenta_pisar)
        self.assertEqual(datos["meses"]["2026-12"], confirmado_dic)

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
