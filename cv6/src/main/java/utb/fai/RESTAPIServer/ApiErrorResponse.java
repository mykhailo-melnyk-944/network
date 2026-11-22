package utb.fai.RESTAPIServer;

public record ApiErrorResponse(int status, String error, String message) {
}
