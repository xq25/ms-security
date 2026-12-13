// Limpieza de datos que dejaron bugs ya corregidos. No forma parte de la inicialización: se corre a mano.
//   I-9 (ADR-022): sesiones huérfanas, de usuarios que ya no existen; guardan su token y su código 2FA.
//
// Uso: MS_SECURITY_DB=<base> mongosh "<uri>" --file docker/init/limpieza.js
//      DRY_RUN=1 … → solo informa.

const DRY = process.env.DRY_RUN === '1';
const target = db.getSiblingDB(process.env.MS_SECURITY_DB || db.getName());
const users = new Set(target.user.find({}, { _id: 1 }).toArray().map((u) => String(u._id)));
const orphans = target.session.find({}, { user: 1, active: 1 }).toArray()
  .filter((s) => !s.user || !users.has(String(s.user.oid)));
const result = DRY ? 0 : target.session.deleteMany({ _id: { $in: orphans.map((s) => s._id) } }).deletedCount;
printjson({ base: target.getName(), simulacro: DRY, sesionesHuerfanas: orphans.length,
  activas: orphans.filter((s) => s.active).length, borradas: result });
