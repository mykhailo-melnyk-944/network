package utb.fai.RESTAPIServer;

public record UserRequest(String name, String email, String phoneNumber) {

    MyUser toUser() {
        return new MyUser(name, email, phoneNumber);
    }
}
