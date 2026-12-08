package backend.ms_security.access.infrastructure.persistence;

import backend.ms_security.access.domain.UserRole;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.util.List;

public interface UserRoleRepository extends MongoRepository<UserRole, String> {
    @Query("{ 'user.$id' : ObjectId(?0) }")
    List<UserRole> getRolesByUser(String user_id);

    @Query("{ 'role.$id' : ObjectId(?0) }")
    List<UserRole> getUsersByRole(String role_id);

    @Query("{'user.$id': ObjectId(?0), 'role.$id': ObjectId(?1)}")
    UserRole getByUserIdAndRoleId(String userId, String roleId );
}
