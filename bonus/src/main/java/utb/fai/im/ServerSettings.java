package utb.fai.im;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.stereotype.Component;

@Component
public class ServerSettings {

	private static final Logger log = LoggerFactory.getLogger(ServerSettings.class);

	private final int tcpPort;
	private final int maxClients;

	public ServerSettings(ApplicationArguments arguments,
			@Value("${im.tcp-port:33000}") int configuredTcpPort,
			@Value("${im.max-clients:50}") int configuredMaxClients) {
		List<String> positionalArguments = arguments.getNonOptionArgs();
		tcpPort = positionalArguments.size() > 0
				? parse(positionalArguments.get(0), configuredTcpPort, 1, 65535)
				: configuredTcpPort;
		maxClients = positionalArguments.size() > 1
				? parse(positionalArguments.get(1), configuredMaxClients, 1, 10_000)
				: configuredMaxClients;
	}

	public int getTcpPort() {
		return tcpPort;
	}

	public int getMaxClients() {
		return maxClients;
	}

	private static int parse(String value, int defaultValue, int min, int max) {
		try {
			int number = Integer.decode(value);
			if (number >= min && number <= max)
				return number;
		} catch (NumberFormatException ignored) {
		}
		log.warn("Argument {} is not valid, using default value {}", value, defaultValue);
		return defaultValue;
	}
}
