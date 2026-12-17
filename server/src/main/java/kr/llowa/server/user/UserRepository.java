package kr.llowa.server.user;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByUuidAndDeletedAtIsNull(String uuid);

    Optional<User> findByProviderAndProviderId(OAuthProvider provider, String providerId);

    boolean existsByNicknameAndIdNot(String nickname, Long id);
}
