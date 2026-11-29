// Prepara el contrato OpenAPI para el escaneo activo autenticado de ZAP:
// - quita las operaciones que cerrarían la sesión o cambiarían al administrador en medio del escaneo
//   (salir, rol y contraseña) y el asistente de IA (consume cuota del modelo), igual que Schemathesis;
// - apunta el servidor a la URL de la API tal como la ve el contenedor de ZAP.
import { readFileSync, writeFileSync } from "node:fs";

const [archivo, servidor] = process.argv.slice(2);
const contrato = JSON.parse(readFileSync(archivo, "utf8"));
const excluir = /sugerencia-ia|\/salir|\/rol$|\/contrasena$/;
const rutas = Object.keys(contrato.paths || {});
for (const ruta of rutas) {
  if (excluir.test(ruta)) delete contrato.paths[ruta];
}
if (servidor) contrato.servers = [{ url: servidor }];
writeFileSync(archivo, JSON.stringify(contrato));
console.log(`Contrato listo para ZAP: ${Object.keys(contrato.paths).length} de ${rutas.length} rutas, servidor ${servidor}.`);
