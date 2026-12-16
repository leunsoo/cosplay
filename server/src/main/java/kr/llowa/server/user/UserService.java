package kr.llowa.server.user;

import java.time.Clock;
import java.time.LocalDateTime;
import kr.llowa.server.common.BusinessException;
import kr.llowa.server.common.ErrorCode;
import kr.llowa.server.user.UserDtos.RegisterRequest;
import kr.llowa.server.user.UserDtos.UpdateProfileRequest;
import kr.llowa.server.user.UserDtos.UserProfile;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    @Transactional(readOnly = true)
    public User getActive(String uuid) {
        return userRepository.findByUuidAndDeletedAtIsNull(uuid)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
    }

    @Transactional(readOnly = true)
    public UserProfile getProfile(String requesterUuid, String targetUuid) {
        User user = getActive(targetUuid);
        return requesterUuid.equals(targetUuid) ? UserProfile.full(user) : UserProfile.publicOnly(user);
    }

    @Transactional
    public User register(String uuid, RegisterRequest req) {
        User user = getActive(uuid);
        if (user.getRole() != Role.TEMP) {
            throw new BusinessException(ErrorCode.ALREADY_REGISTERED);
        }
        checkNickname(req.nickname(), user);
        user.register(req.nickname(), req.name(), req.gender(), req.phone(), req.birthDate(), req.email(),
                blankToNull(req.profileImageUri()), blankToNull(req.introduction()));
        flushNickname();
        return user;
    }

    @Transactional
    public void updateProfile(String requesterUuid, UpdateProfileRequest req) {
        requireSelf(requesterUuid, req.uuid());
        User user = getActive(requesterUuid);
        checkNickname(req.nickname(), user);
        String image = req.removeProfileImage() ? null
                : (req.profileImageUri() == null ? user.getProfileImageUri() : blankToNull(req.profileImageUri()));
        user.updateProfile(req.nickname(), req.name(), req.gender(), req.phone(), req.birthDate(), req.email(),
                image, blankToNull(req.introduction()), blankToNull(req.socialLink()));
        flushNickname();
    }

    @Transactional
    public User withdraw(String requesterUuid, String targetUuid) {
        requireSelf(requesterUuid, targetUuid);
        User user = getActive(requesterUuid);
        user.withdraw(LocalDateTime.now(clock));
        events.publishEvent(new UserWithdrawnEvent(user));
        return user;
    }

    private void requireSelf(String requesterUuid, String targetUuid) {
        if (!requesterUuid.equals(targetUuid)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
    }

    private void checkNickname(String nickname, User user) {
        if (userRepository.existsByNicknameAndIdNot(nickname, user.getId())) {
            throw new BusinessException(ErrorCode.DUPLICATE_NICKNAME);
        }
    }

    /** 동시에 같은 닉네임으로 가입하는 경우 유니크 제약에서 걸리므로 같은 에러로 바꿔 준다. */
    private void flushNickname() {
        try {
            userRepository.flush();
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(ErrorCode.DUPLICATE_NICKNAME);
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s;
    }
}
