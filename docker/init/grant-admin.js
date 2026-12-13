// Da el rol admin a un usuario que ya se registró de la forma normal (ADR-010 §6).
// No crea usuarios ni guarda contraseñas en ningún archivo.
//
// Uso: ADMIN_EMAIL=<correo> MS_SECURITY_DB=<base> mongosh "<uri>" --file docker/init/grant-admin.js
//      DRY_RUN=1 … → solo informa.

const DRY = process.env.DRY_RUN === '1';
const target = db.getSiblingDB(process.env.MS_SECURITY_DB || db.getName());
const email = (process.env.ADMIN_EMAIL || '').trim().toLowerCase(); // mismo criterio que ADR-018
if (!email) throw new Error('Falta ADMIN_EMAIL');

const user = target.user.findOne({ email });
if (!user) throw new Error('No hay un usuario con ese correo en ' + target.getName() + ': debe registrarse primero');
const admin = target.role.findOne({ name: 'admin' });
if (!admin) throw new Error('No existe el rol admin: correr antes mongo-init.js');

if (target.userRole.findOne({ 'user.$id': user._id, 'role.$id': admin._id })) {
  print('El usuario ya tiene el rol admin');
} else {
  if (!DRY) {
    target.userRole.insertOne({ user: new DBRef('user', user._id), role: new DBRef('role', admin._id),
      _class: 'backend.ms_security.access.domain.UserRole' });
  }
  print((DRY ? '[simulacro] ' : '') + 'Rol admin asignado al usuario ' + user._id);
}
