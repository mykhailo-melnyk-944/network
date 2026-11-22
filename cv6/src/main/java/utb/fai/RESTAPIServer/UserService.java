package utb.fai.RESTAPIServer;

import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private static final Sort BY_ID = Sort.by("id");
    private static final String INVALID_DATA_MESSAGE =
            "Name must not be empty, email must look like example@domain.com and phone number like +420123456789";

    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public List<MyUser> findAll() {
        return userRepository.findAll(BY_ID);
    }

    @Transactional(readOnly = true)
    public List<MyUser> search(String name, String email, String phoneNumber) {
        return userRepository.findAll(UserSearchSpecifications.matching(name, email, phoneNumber), BY_ID);
    }

    @Transactional(readOnly = true)
    public MyUser findById(Long id) {
        return userRepository.findById(id).orElseThrow(() -> new UserNotFoundException(id));
    }

    @Transactional
    public MyUser create(UserRequest request) {
        MyUser user = request.toUser();
        requireValid(user);
        return userRepository.save(user);
    }

    @Transactional
    public MyUser update(Long id, UserRequest request) {
        MyUser existing = findById(id);
        MyUser candidate = request.toUser();
        requireValid(candidate);
        existing.setName(candidate.getName());
        existing.setEmail(candidate.getEmail());
        existing.setPhoneNumber(candidate.getPhoneNumber());
        return userRepository.save(existing);
    }

    @Transactional
    public MyUser delete(Long id) {
        MyUser user = userRepository.findById(id)
                .orElseThrow(() -> new InvalidUserRequestException("User with id " + id + " does not exist"));
        userRepository.delete(user);
        return user;
    }

    @Transactional
    public void deleteAll() {
        userRepository.deleteAllInBatch();
    }

    private static void requireValid(MyUser user) {
        if (!user.isUserDataValid()) {
            throw new InvalidUserRequestException(INVALID_DATA_MESSAGE);
        }
    }
}
