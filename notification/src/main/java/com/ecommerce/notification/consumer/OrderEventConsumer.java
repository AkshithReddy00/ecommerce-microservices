package com.ecommerce.notification.consumer;

import com.ecommerce.notification.payload.OrderCreatedEvent;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
public class OrderEventConsumer {

    @RabbitListener(queues = "${rabbitmq.queue.name}")
    public void handleOrderEvent(OrderCreatedEvent orderEvent) {
        System.out.println("Received order event: " + orderEvent);

        long orderId = orderEvent.getOrderId();
        String status = String.valueOf(orderEvent.getStatus());
        System.out.println("Received orderid : " + orderId);
        System.out.println("Received status : " + status);
    }
}
