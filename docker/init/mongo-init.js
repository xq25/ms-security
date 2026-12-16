// Script de inicialización de ms-security (ADR-010 §6, ADR-013).
//
// Aplica docker/init/permisos.json, la fuente única de roles y permisos:
//   1. roles del sistema: renombra los viejos sin cambiar su id (Patient → patient, …) o los crea;
//   2. permisos: convierte el formato viejo ? → {id}, borra los "retirados" y crea o actualiza los del archivo;
//   3. asignaciones: cada permiso del archivo queda exactamente con los roles del sistema que lista;
//      las asignaciones a roles que no son del sistema no se tocan;
//   4. índices (I-7, I-8 y los de roles y permisos);
//   5. informe: lo que hay en la base y no está en el archivo (no se borra).
//
//   6. usuarios fijos (ADR-026): dos admin, dos doctor y dos patient; los crea si no existen, con perfil vacío y su rol.
//
// Idempotente: correrlo dos veces no duplica nada. Las contraseñas de los usuarios fijos van como hash PBKDF2,
// nunca en claro; si un usuario fijo ya existe, no se toca su contraseña. Para dar admin a otro usuario: grant-admin.js.
//
// Uso (ver docker/init/README.md):
//   MS_SECURITY_DB=ms-security-refactor mongosh "<uri>" --file docker/init/mongo-init.js
//   DRY_RUN=1 …  → solo informa lo que haría, sin escribir.

const fs = require('fs');
const path = require('path');

const DRY = process.env.DRY_RUN === '1';
const target = db.getSiblingDB(process.env.MS_SECURITY_DB || db.getName());
const file = process.env.PERMISOS_JSON || path.join(__dirname, 'permisos.json');
const data = JSON.parse(fs.readFileSync(file, 'utf8'));

const CLASS = {
  role: 'backend.ms_security.access.domain.Role',
  permission: 'backend.ms_security.access.domain.Permission',
  rolePermission: 'backend.ms_security.access.domain.RolePermission',
  user: 'backend.ms_security.user.domain.User',
  profile: 'backend.ms_security.user.domain.Profile',
  userRole: 'backend.ms_security.access.domain.UserRole',
};
const SYSTEM_ROLES = data.roles.map((r) => r.name);
const report = { base: target.getName(), simulacro: DRY, roles: [], permisos: { convertidos: 0, creados: 0, actualizados: 0, retirados: 0 },
  asignaciones: { creadas: 0, quitadas: 0 }, usuariosFijos: [], indices: [], avisos: [], fueraDelArchivo: { roles: [], permisos: [] } };

const write = (fn) => (DRY ? null : fn());
const key = (method, url) => method + ' ' + url;
const toPattern = (url) => url.replace(/\?/g, '{id}');

// ---- 1. Roles del sistema ----
const roleIds = {};
for (const role of data.roles) {
  let doc = target.role.findOne({ name: role.name });
  const old = role.renombraDe ? target.role.findOne({ name: role.renombraDe }) : null;
  if (doc && old) {
    report.avisos.push(`Existen "${role.name}" y "${role.renombraDe}": no se renombra; decidir a mano`);
  } else if (!doc && old) {
    write(() => target.role.updateOne({ _id: old._id }, { $set: { name: role.name, description: role.description } }));
    report.roles.push(`${role.renombraDe} → ${role.name} (mismo id)`);
    doc = old;
  } else if (!doc) {
    const id = new ObjectId();
    write(() => target.role.insertOne({ _id: id, name: role.name, description: role.description, _class: CLASS.role }));
    report.roles.push(`${role.name}: creado`);
    doc = { _id: id };
  } else if (doc.description !== role.description) {
    write(() => target.role.updateOne({ _id: doc._id }, { $set: { description: role.description } }));
  }
  roleIds[role.name] = doc._id;
}

// ---- 2. Permisos ----
// 2a. Formato viejo: ? → {id} (ADR-013: un hueco se escribe siempre {id}).
for (const p of target.permission.find({ url: /\?/ }).toArray()) {
  const url = toPattern(p.url);
  if (target.permission.findOne({ url, method: p.method, _id: { $ne: p._id } })) {
    report.avisos.push(`${key(p.method, p.url)}: ya existe como ${url}; no se convierte`);
    continue;
  }
  write(() => target.permission.updateOne({ _id: p._id }, { $set: { url } }));
  report.permisos.convertidos++;
}
const findPermission = (method, url) =>
  target.permission.findOne({ method, url }) || (DRY ? target.permission.findOne({ method, url: url.replace(/\{id\}/g, '?') }) : null);

// 2b. Retirados: rutas que no existen. Se borran con sus asignaciones.
for (const r of data.retirados) {
  const p = findPermission(r.method, r.url);
  if (!p) continue;
  write(() => { target.rolePermission.deleteMany({ 'permission.$id': p._id }); target.permission.deleteOne({ _id: p._id }); });
  report.permisos.retirados++;
}

// 2c. Permisos del archivo.
const permissionIds = {};
for (const p of data.permisos) {
  const doc = findPermission(p.method, p.url);
  if (!doc) {
    const id = new ObjectId();
    write(() => target.permission.insertOne({ _id: id, url: p.url, method: p.method, model: p.model, _class: CLASS.permission }));
    report.permisos.creados++;
    permissionIds[key(p.method, p.url)] = { id, nuevo: true };
  } else {
    if (doc.model !== p.model) {
      write(() => target.permission.updateOne({ _id: doc._id }, { $set: { model: p.model } }));
      report.permisos.actualizados++;
    }
    permissionIds[key(p.method, p.url)] = { id: doc._id, nuevo: false };
  }
}

// ---- 3. Asignaciones: cada permiso del archivo, exactamente con los roles del sistema que lista ----
const systemRoleIds = Object.values(roleIds);
const systemRoleName = {};
for (const [name, id] of Object.entries(roleIds)) systemRoleName[String(id)] = name;
for (const p of data.permisos) {
  const { id: permissionId, nuevo } = permissionIds[key(p.method, p.url)];
  const current = nuevo ? [] : target.rolePermission.find({ 'permission.$id': permissionId, 'role.$id': { $in: systemRoleIds } }).toArray();
  const currentNames = new Set(current.map((rp) => systemRoleName[String(rp.role.oid)]));
  for (const rp of current) {
    if (!p.roles.includes(systemRoleName[String(rp.role.oid)])) {
      write(() => target.rolePermission.deleteOne({ _id: rp._id }));
      report.asignaciones.quitadas++;
    }
  }
  for (const name of p.roles) {
    if (currentNames.has(name)) continue;
    write(() => target.rolePermission.insertOne({ role: new DBRef('role', roleIds[name]), permission: new DBRef('permission', permissionId),
      _class: CLASS.rolePermission }));
    report.asignaciones.creadas++;
  }
}

// ---- 4. Índices ----
const INDEXES = [
  ['role', { name: 1 }, { unique: true, name: 'rol_por_nombre' }],
  ['permission', { url: 1, method: 1 }, { unique: true, name: 'permiso_por_ruta' }],
  ['rolePermission', { 'role.$id': 1, 'permission.$id': 1 }, { unique: true, name: 'rol_permiso_unico' }],
  ['userRole', { 'user.$id': 1, 'role.$id': 1 }, { unique: true, name: 'usuario_rol_unico' }],
  ['user', { email: 1 }, { unique: true, name: 'email_unico' }], // I-7, ADR-018
  ['profile', { 'user.$id': 1 }, { unique: true, name: 'perfil_por_usuario', partialFilterExpression: { 'user.$id': { $exists: true } } }], // I-8, ADR-020
  ['session', { 'user.$id': 1 }, { name: 'sesiones_por_usuario' }], // borrar un usuario, ADR-022
  ['password_reset', { expiration: 1 }, { expireAfterSeconds: 0, name: 'reset_vencido' }], // ADR-025: Mongo borra los enlaces vencidos
];
for (const [collection, keys, options] of INDEXES) {
  // En una base nueva la colección puede no existir todavía: createIndex la crea.
  const current = target.getCollectionNames().includes(collection) ? target[collection].getIndexes() : [];
  const exists = current.some((i) => i.name === options.name);
  if (exists) continue;
  try {
    write(() => target[collection].createIndex(keys, options));
    report.indices.push(`${collection}.${options.name}: creado`);
  } catch (e) {
    report.avisos.push(`${collection}.${options.name}: no se pudo crear (${e.codeName || e.message}); revisar repetidos`);
  }
}

// ---- 6. Usuarios fijos (ADR-026) ----
// Dos administradores, dos médicos y dos pacientes, con _id fijo: ms-clasificator guarda ese _id en doctor.user_id y
// patient.user_id, y su docker/init/03-usuarios-demo.sql usa los mismos (cambiar uno exige cambiarlo en los dos scripts).
// Contraseña como hash PBKDF2-SHA256 con el formato de Pbkdf2PasswordHasher; la contraseña inicial se entrega aparte.
const FIXED_USERS = [
  { id: '6b22fe2235a4f33640000001', role: 'admin', name: 'Felipe Buitrago Carmona', email: 'felipe.buitrago@ucaldas.edu.co',
    password: 'pbkdf2-sha256$600000$M3l7eUV2L/Y2Xz+0hwDXPw==$33RcY3/5rUQYqeZGWDvI6LfhAv14HnpAu1GEYTVBjqw=' },
  { id: '6b22fe2235a4f33640000002', role: 'admin', name: 'Jacobo Quintero Ramirez', email: 'jacobo.quintero54102@ucaldas.edu.co',
    password: 'pbkdf2-sha256$600000$xNrE3r/xv0cpOEGD1hmLug==$A6sbg1AQe4+LZxIe4yNjmANye+BN3d8RTLGLf/WCEYA=' },
  { id: '6b22fe2235a4f33640000003', role: 'doctor', name: 'Felipe Buitrago Carmona', email: 'felipebuitragocarmona@gmail.com',
    password: 'pbkdf2-sha256$600000$sjB9bqirC8dQQUkq5iS5JA==$zBC3diiUOWJad4crIx/ngze+Jsg3hwNLzr9rxly5sYo=' },
  { id: '6b22fe2235a4f33640000004', role: 'doctor', name: 'Jacobo Quintero Ramirez', email: 'jacoboq92@gmail.com',
    password: 'pbkdf2-sha256$600000$QaTKpcra10/kia+ACkejww==$bZIJcAjwHhaQBAKAQmdq02Pdjwq5Z4Rt03VOZHU1ikI=' },
  { id: '6b22fe2235a4f33640000005', role: 'patient', name: 'Felipe Buitrago Carmona', email: 'felipebuitragocarmona+paciente@gmail.com',
    password: 'pbkdf2-sha256$600000$ElW0HNh8D3Wq6ayzH0iMIw==$LNC7sgLyaOgxKJ3hsNkEzYmhQuykcOPvQbiQVhHtlzI=' },
  { id: '6b22fe2235a4f33640000006', role: 'patient', name: 'Jacobo Quintero Ramirez', email: 'jacoboq92+paciente@gmail.com',
    password: 'pbkdf2-sha256$600000$9sL0VKYG07OL+ZpuYG1HVg==$rkpoV1LhMvPQ1lwC3LeNyuPKqgreOOKfMtFTNEaFRrg=' },
];
for (const fixed of FIXED_USERS) {
  const email = fixed.email.trim().toLowerCase(); // mismo criterio que ADR-018
  const id = new ObjectId(fixed.id);
  let user = target.user.findOne({ email });
  let estado = 'ya existía';
  if (!user) {
    write(() => target.user.insertOne({ _id: id, name: fixed.name, email, password: fixed.password, _class: CLASS.user }));
    user = { _id: id };
    estado = 'creado';
  } else if (!user._id.equals(id)) {
    report.avisos.push(`${email} ya existía con _id ${user._id}, no ${fixed.id}: ms-clasificator no lo enlazará (ADR-026)`);
  }
  if (estado === 'creado' || !target.profile.findOne({ 'user.$id': user._id })) {
    write(() => target.profile.insertOne({ user: new DBRef('user', user._id), _class: CLASS.profile }));
  }
  if (estado === 'creado' || !target.userRole.findOne({ 'user.$id': user._id, 'role.$id': roleIds[fixed.role] })) {
    write(() => target.userRole.insertOne({ user: new DBRef('user', user._id), role: new DBRef('role', roleIds[fixed.role]), _class: CLASS.userRole }));
    if (estado !== 'creado') estado = `rol ${fixed.role} asignado`;
  }
  report.usuariosFijos.push(`${email} (${fixed.role}): ${estado}`);
}

// ---- 5. Informe ----
const inFile = new Set(data.permisos.map((p) => key(p.method, p.url)));
const retired = new Set(data.retirados.map((r) => key(r.method, r.url)));
for (const p of target.permission.find({}, { url: 1, method: 1 }).toArray()) {
  const k = key(p.method, toPattern(p.url));
  if (!inFile.has(k) && !retired.has(k)) report.fueraDelArchivo.permisos.push(k);
}
const renamedFrom = new Set(data.roles.map((r) => r.renombraDe).filter(Boolean));
for (const r of target.role.find({}, { name: 1 }).toArray()) {
  if (!SYSTEM_ROLES.includes(r.name) && !renamedFrom.has(r.name)) report.fueraDelArchivo.roles.push(r.name);
}
if (!DRY) {
  report.permisosPorRol = {};
  for (const [name, id] of Object.entries(roleIds)) report.permisosPorRol[name] = target.rolePermission.countDocuments({ 'role.$id': id });
  report.totales = { roles: target.role.countDocuments(), permisos: target.permission.countDocuments(), rolePermission: target.rolePermission.countDocuments() };
}
printjson(report);
