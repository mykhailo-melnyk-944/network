package utb.fai;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken;
import org.eclipse.paho.client.mqttv3.MqttCallback;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;

import utb.fai.API.HumiditySensor;
import utb.fai.API.IrrigationSystem;
import utb.fai.Types.FaultType;

public class SoilMoistureMQTTClient {

    private static final int QOS = 1;
    private static final long HUMIDITY_PERIOD_SECONDS = 10;
    private static final long IRRIGATION_DURATION_SECONDS = 30;

    private MqttClient client;

    private HumiditySensor humiditySensor;
    private IrrigationSystem irrigationSystem;

    private final Object sensorLock = new Object();
    private final Object irrigationLock = new Object();

    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(2);
    private final ExecutorService commandExecutor = Executors.newSingleThreadExecutor();

    private ScheduledFuture<?> irrigationTimer;
    private long irrigationGeneration;
    private volatile boolean stopped;

    public SoilMoistureMQTTClient(HumiditySensor sensor, IrrigationSystem irrigation) {
        this.humiditySensor = sensor;
        this.irrigationSystem = irrigation;
    }

    public void start() {
        try {
            client = new MqttClient(Config.BROKER, Config.CLIENT_ID, new MemoryPersistence());
            client.setCallback(new MqttCallback() {
                @Override
                public void connectionLost(Throwable cause) {
                    System.err.println("Connection to broker lost: " + cause);
                    shutdown(1);
                }

                @Override
                public void messageArrived(String topic, MqttMessage message) {
                    String command = new String(message.getPayload(), StandardCharsets.UTF_8).trim();
                    try {
                        commandExecutor.execute(() -> handleCommand(command));
                    } catch (RuntimeException e) {
                        System.err.println("Command rejected: " + command);
                    }
                }

                @Override
                public void deliveryComplete(IMqttDeliveryToken token) {
                }
            });

            MqttConnectOptions options = new MqttConnectOptions();
            options.setCleanSession(true);
            options.setAutomaticReconnect(false);
            client.connect(options);
            client.subscribe(Config.TOPIC_IN, QOS);
            System.out.println("Connected to " + Config.BROKER);
        } catch (MqttException e) {
            System.err.println("Unable to connect to broker " + Config.BROKER + ": " + e.getMessage());
            shutdown(1);
            return;
        }

        Runtime.getRuntime().addShutdownHook(new Thread(this::closeClient));

        scheduler.scheduleAtFixedRate(this::sendHumidity, 0, HUMIDITY_PERIOD_SECONDS, TimeUnit.SECONDS);
    }

    private void handleCommand(String command) {
        switch (command) {
            case Config.REQUEST_GET_HUMIDITY -> sendHumidity();
            case Config.REQUEST_GET_STATUS -> sendStatus();
            case Config.REQUEST_START_IRRIGATION -> startIrrigation();
            case Config.REQUEST_STOP_IRRIGATION -> stopIrrigation();
            default -> System.err.println("Unknown command ignored: " + command);
        }
    }

    private void sendHumidity() {
        if (stopped) {
            return;
        }
        synchronized (sensorLock) {
            float value = humiditySensor.readRAWValue();
            if (humiditySensor.hasFault()) {
                publishFault(FaultType.HUMIDITY_SENSOR_FAULT);
                return;
            }
            publish(Config.RESPONSE_HUMIDITY + ";" + new BigDecimal(Float.toString(value)).toPlainString());
        }
    }

    private void sendStatus() {
        synchronized (irrigationLock) {
            publishStatus();
        }
    }

    private void startIrrigation() {
        synchronized (irrigationLock) {
            cancelIrrigationTimer();
            if (!irrigationSystem.isActive()) {
                irrigationSystem.activate();
                if (irrigationSystem.hasFault() || !irrigationSystem.isActive()) {
                    publishFault(FaultType.IRRIGATION_SYSTEM_FAULT);
                    return;
                }
            }
            publishStatus();
            long generation = irrigationGeneration;
            irrigationTimer = scheduler.schedule(() -> autoStopIrrigation(generation), IRRIGATION_DURATION_SECONDS,
                    TimeUnit.SECONDS);
        }
    }

    private void stopIrrigation() {
        synchronized (irrigationLock) {
            cancelIrrigationTimer();
            deactivateIrrigation();
        }
    }

    private void autoStopIrrigation(long generation) {
        synchronized (irrigationLock) {
            if (stopped || generation != irrigationGeneration) {
                return;
            }
            irrigationTimer = null;
            deactivateIrrigation();
        }
    }

    private void deactivateIrrigation() {
        if (irrigationSystem.isActive()) {
            irrigationSystem.deactivate();
            if (irrigationSystem.hasFault() || irrigationSystem.isActive()) {
                publishFault(FaultType.IRRIGATION_SYSTEM_FAULT);
                return;
            }
        }
        publishStatus();
    }

    private void cancelIrrigationTimer() {
        irrigationGeneration++;
        if (irrigationTimer != null) {
            irrigationTimer.cancel(false);
            irrigationTimer = null;
        }
    }

    private void publishStatus() {
        String state = irrigationSystem.isActive() ? "irrigation_on" : "irrigation_off";
        publish(Config.RESPONSE_STATUS + ";" + state);
    }

    private void publishFault(FaultType fault) {
        publish(Config.RESPONSE_FAULT + ";" + fault);
    }

    private void publish(String payload) {
        if (stopped || client == null || !client.isConnected()) {
            return;
        }
        try {
            MqttMessage message = new MqttMessage(payload.getBytes(StandardCharsets.UTF_8));
            message.setQos(QOS);
            client.publish(Config.TOPIC_OUT, message);
            System.out.println("Sent: " + payload);
        } catch (MqttException e) {
            System.err.println("Unable to send message " + payload + ": " + e.getMessage());
        }
    }

    private void shutdown(int exitCode) {
        if (stopped) {
            return;
        }
        stopped = true;
        scheduler.shutdownNow();
        commandExecutor.shutdownNow();
        new Thread(() -> System.exit(exitCode)).start();
    }

    private void closeClient() {
        stopped = true;
        scheduler.shutdownNow();
        commandExecutor.shutdownNow();
        try {
            if (client != null) {
                if (client.isConnected()) {
                    client.disconnect(1000);
                }
                client.close();
            }
        } catch (MqttException e) {
            System.err.println("Unable to close MQTT client: " + e.getMessage());
        }
    }
}
