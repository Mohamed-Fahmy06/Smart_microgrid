/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package src.main.java.com.smartgrid.exception;

/**
 *
 * @author hp
 */

public class InsufficientBalanceException extends GridException {
    public InsufficientBalanceException(String message) {
        super(message);
    }
}