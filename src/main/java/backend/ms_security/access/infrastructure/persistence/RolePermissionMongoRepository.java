package backend.ms_security.access.infrastructure.persistence;

import backend.ms_security.access.domain.RolePermission;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.util.List;

interface RolePermissionMongoRepository extends MongoRepository<RolePermission, String> {

    @Query("{'role.$id': ObjectId(?0)}")
    List<RolePermission> getPermissionsByRole(String roleId);

    @Query("{'permission.$id': ObjectId(?0)}")
    List<RolePermission> getRolesByPermission(String permissionId);

    @Query("{'role.$id': ObjectId(?0),'permission.$id': ObjectId(?1)}")
    RolePermission getRolePermission(String roleId, String permissionId);
}
