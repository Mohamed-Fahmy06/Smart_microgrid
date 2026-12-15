/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package src.main.java.com.smartgrid.util;

/**
 *
 * @author hp
 */

import java.util.concurrent.atomic.AtomicInteger;

public class IdGenerator {
    private static final AtomicInteger NODE_SEQ = new AtomicInteger(100);
    private static final AtomicInteger ORDER_SEQ = new AtomicInteger(5000);

    public static String nextNodeId() {
        return "NODE-" + NODE_SEQ.incrementAndGet();
    }

    public static String nextOrderId() {
        return "ORD-" + ORDER_SEQ.incrementAndGet();
    }
}
