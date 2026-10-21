import java.awt.BorderLayout;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.sql.SQLException;

public class CustomerOrdersInterface extends JFrame {
    private final User customer;
    private final OrderService service;
    private final DefaultTableModel model = new DefaultTableModel(
            new Object[] { "Order ID", "Restaurant", "Status", "Delivery Address", "Total" }, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    public CustomerOrdersInterface(User customer, OrderService service) {
        this.customer = customer; this.service = service;
        setTitle("My Orders");
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setLayout(new BorderLayout(6, 6));
        JTable table = new JTable(model);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        add(new JScrollPane(table), BorderLayout.CENTER);
        JButton refresh = new JButton("Refresh");
        JButton cancel = new JButton("Cancel Pending Order");
        cancel.setEnabled(false);
        table.getSelectionModel().addListSelectionListener(event -> {
            int row = table.getSelectedRow();
            cancel.setEnabled(row >= 0 && "Pending".equals(model.getValueAt(row, 2)));
        });
        JPanel actions = new JPanel(); actions.add(refresh); actions.add(cancel);
        add(actions, BorderLayout.SOUTH);
        refresh.addActionListener(event -> reload());
        cancel.addActionListener(event -> {
            int row = table.getSelectedRow();
            if (row < 0) return;
            int id = ((Number) model.getValueAt(row, 0)).intValue();
            if (JOptionPane.showConfirmDialog(this, "Cancel order #" + id + "?", "Cancel Order",
                    JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
            try { service.cancelOrder(customer, id); }
            catch (SQLException | IllegalArgumentException ex) { showError(ex); }
            reload();
        });
        setSize(800, 400); setLocationRelativeTo(null); reload();
    }
    private void reload() {
        try {
            java.util.List<OrderService.OrderSummary> orders = service.listOrders(customer);
            model.setRowCount(0);
            for (OrderService.OrderSummary order : orders)
                model.addRow(new Object[] { order.id, order.restaurant, order.status, order.address, order.total });
        } catch (SQLException ex) { showError(ex); }
    }
    private void showError(Exception ex) {
        JOptionPane.showMessageDialog(this, ex.getMessage(), "Orders", JOptionPane.ERROR_MESSAGE);
    }
}
