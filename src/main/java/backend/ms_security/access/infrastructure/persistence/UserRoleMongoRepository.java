package backend.ms_security.access.infrastructure.persistence;

import backend.ms_security.access.domain.UserRole;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.util.List;

interface UserRoleMongoRepository extends MongoRepository<UserRole, String> {

    @Query("{ 'user.$id' : ObjectId(?0) }")
    List<UserRole> getRolesByUser(String userId);

    @Query("{ 'role.$id' : ObjectId(?0) }")
    List<UserRole> getUsersByRole(String roleId);

    @Query("{'user.$id': ObjectId(?0), 'role.$id': ObjectId(?1)}")
    UserRole getByUserIdAndRoleId(String userId, String roleId);
}
