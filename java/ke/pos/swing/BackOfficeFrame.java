package ke.pos.swing;

import ke.pos.AppContext;
import ke.pos.dao.DaoException;
import ke.pos.model.PaymentMethod;
import ke.pos.model.Permission;
import ke.pos.model.Product;
import ke.pos.model.Receipt;
import ke.pos.model.User;
import ke.pos.service.Permissions;
import ke.pos.util.Money;

import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.RowFilter;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.KeyEvent;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * Swing back office for SUPERVISOR and ADMIN: product add/edit/delete and the daily report.
 * Layout: JMenuBar on top, BorderLayout for the frame, GridBagLayout for the filter bar and the product form.
 */
public final class BackOfficeFrame extends JFrame {
    private final AppContext ctx;
    private final User user;
    private final ProductTableModel model = new ProductTableModel();
    private final JTable table = new JTable(model);
    private final TableRowSorter<ProductTableModel> sorter = new TableRowSorter<>(model);
    private final JTextField filterField = new JTextField(24);
    private final JLabel statusLabel = new JLabel("Ready");
    private final JProgressBar progressBar = new JProgressBar(0, 100);

    /** Opens the back office on the Swing event-dispatch thread. */
    public static void open(AppContext ctx, User user) {
        SwingUtilities.invokeLater(() -> {
            try {
                new BackOfficeFrame(ctx, user).setVisible(true);
            } catch (RuntimeException e) {
                JOptionPane.showMessageDialog(null, e.getMessage(), "Back office", JOptionPane.ERROR_MESSAGE);
            }
        });
    }

    private BackOfficeFrame(AppContext ctx, User user) {
        super("Back Office - " + user.fullName() + " (" + user.role() + ")");
        Permissions.require(user, Permission.ACCESS_BACK_OFFICE);
        this.ctx = ctx;
        this.user = user;

        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setJMenuBar(buildMenuBar());
        getContentPane().setLayout(new BorderLayout(8, 8));
        getContentPane().add(buildFilterPanel(), BorderLayout.NORTH);
        getContentPane().add(new JScrollPane(table), BorderLayout.CENTER);
        getContentPane().add(buildStatusPanel(), BorderLayout.SOUTH);

        table.setRowSorter(sorter);
        table.setRowHeight(24);
        StockAwareRenderer renderer = new StockAwareRenderer();
        table.setDefaultRenderer(String.class, renderer);
        table.setDefaultRenderer(BigDecimal.class, renderer);
        table.setDefaultRenderer(Integer.class, renderer);

        setSize(920, 580);
        setLocationRelativeTo(null);
        reload();
    }

    // ------------------------------------------------------------------ UI construction

    private JMenuBar buildMenuBar() {
        JMenuBar bar = new JMenuBar();

        JMenu file = new JMenu("File");
        JMenuItem reload = new JMenuItem("Reload");
        reload.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_R, java.awt.event.InputEvent.CTRL_DOWN_MASK));
        reload.addActionListener(e -> reload());
        JMenuItem close = new JMenuItem("Close");
        close.addActionListener(e -> dispose());
        file.add(reload);
        file.addSeparator();
        file.add(close);

        JMenu products = new JMenu("Products");
        JMenuItem add = new JMenuItem("Add...");
        add.addActionListener(e -> addProduct());
        JMenuItem edit = new JMenuItem("Edit...");
        edit.addActionListener(e -> editProduct());
        JMenuItem delete = new JMenuItem("Delete");
        delete.addActionListener(e -> deleteProduct());
        add.setEnabled(user.role().has(Permission.EDIT_PRODUCTS));
        edit.setEnabled(user.role().has(Permission.EDIT_PRODUCTS));
        delete.setEnabled(user.role().has(Permission.DELETE_PRODUCTS));
        products.add(add);
        products.add(edit);
        products.add(delete);

        JMenu reports = new JMenu("Reports");
        JMenuItem daily = new JMenuItem("Daily report...");
        daily.setEnabled(user.role().has(Permission.VIEW_REPORTS));
        daily.addActionListener(e -> showDailyReport());
        reports.add(daily);

        bar.add(file);
        bar.add(products);
        bar.add(reports);
        return bar;
    }

    private JPanel buildFilterPanel() {
        JPanel p = new JPanel(new GridBagLayout());
        GridBagConstraints label = new GridBagConstraints();
        label.gridx = 0;
        label.insets = new Insets(8, 10, 4, 6);
        p.add(new JLabel("Filter:"), label);

        GridBagConstraints field = new GridBagConstraints();
        field.gridx = 1;
        field.weightx = 1.0;
        field.fill = GridBagConstraints.HORIZONTAL;
        field.insets = new Insets(8, 0, 4, 10);
        p.add(filterField, field);

        filterField.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { applyFilter(); }
            @Override public void removeUpdate(DocumentEvent e) { applyFilter(); }
            @Override public void changedUpdate(DocumentEvent e) { applyFilter(); }
        });
        return p;
    }

    private JPanel buildStatusPanel() {
        JPanel p = new JPanel(new BorderLayout(8, 0));
        p.setBorder(javax.swing.BorderFactory.createEmptyBorder(4, 10, 6, 10));
        progressBar.setStringPainted(true);
        progressBar.setPreferredSize(new java.awt.Dimension(180, 18));
        p.add(statusLabel, BorderLayout.CENTER);
        p.add(progressBar, BorderLayout.EAST);
        return p;
    }

    private void applyFilter() {
        String text = filterField.getText().trim();
        sorter.setRowFilter(text.isEmpty() ? null : RowFilter.regexFilter("(?i)" + Pattern.quote(text)));
    }

    // ------------------------------------------------------------------ product actions

    private void reload() {
        runAsync("Loading products...", () -> ctx.productAdmin().list(user), products -> {
            model.setProducts(products);
            statusLabel.setText(products.size() + " products");
        });
    }

    private void addProduct() {
        Product p = ProductDialog.show(this, null);
        if (p != null) {
            runAsync("Saving product...", () -> ctx.productAdmin().add(user, p), saved -> reload());
        }
    }

    private void editProduct() {
        Product selected = selectedProduct();
        if (selected == null) {
            return;
        }
        Product edited = ProductDialog.show(this, selected);
        if (edited != null) {
            runAsync("Saving product...", () -> {
                ctx.productAdmin().update(user, edited);
                return edited;
            }, saved -> reload());
        }
    }

    private void deleteProduct() {
        Product selected = selectedProduct();
        if (selected == null) {
            return;
        }
        int answer = JOptionPane.showConfirmDialog(this,
                "Delete '" + selected.name() + "'?\n(Products that already appear on sales are deactivated instead.)",
                "Confirm delete", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (answer == JOptionPane.YES_OPTION) {
            runAsync("Deleting product...", () -> ctx.productAdmin().delete(user, selected.id()), removed -> reload());
        }
    }

    private Product selectedProduct() {
        int viewRow = table.getSelectedRow();
        if (viewRow < 0) {
            JOptionPane.showMessageDialog(this, "Select a product first.", "No selection", JOptionPane.INFORMATION_MESSAGE);
            return null;
        }
        return model.getAt(table.convertRowIndexToModel(viewRow));
    }

    /** Runs database work off the event-dispatch thread and reports errors in a dialog. */
    private <T> void runAsync(String busyText, Callable<T> work, Consumer<T> onDone) {
        statusLabel.setText(busyText);
        progressBar.setIndeterminate(true);
        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception {
                return work.call();
            }

            @Override
            protected void done() {
                progressBar.setIndeterminate(false);
                try {
                    onDone.accept(get());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    statusLabel.setText("Failed");
                    showError(e.getCause());
                }
            }
        }.execute();
    }

    private void showError(Throwable t) {
        String title = t instanceof DaoException ? "Database error" : "Error";
        JOptionPane.showMessageDialog(this, t.getMessage() == null ? t.toString() : t.getMessage(), title,
                JOptionPane.ERROR_MESSAGE);
    }

    // ------------------------------------------------------------------ daily report

    private void showDailyReport() {
        Permissions.require(user, Permission.VIEW_REPORTS);
        String input = JOptionPane.showInputDialog(this, "Report date (yyyy-MM-dd):", LocalDate.now().toString());
        if (input == null) {
            return;
        }
        LocalDate day;
        try {
            day = LocalDate.parse(input.trim());
        } catch (DateTimeParseException e) {
            JOptionPane.showMessageDialog(this, "Please use the format yyyy-MM-dd.", "Invalid date",
                    JOptionPane.WARNING_MESSAGE);
            return;
        }
        new ReportWorker(day).execute();
    }

    /** Loads every receipt of a day in the background and reports progress through {@code process()}. */
    private final class ReportWorker extends SwingWorker<List<Receipt>, Integer> {
        private final LocalDate day;

        ReportWorker(LocalDate day) {
            this.day = day;
            progressBar.setIndeterminate(false);
            progressBar.setValue(0);
            statusLabel.setText("Loading report for " + day + "...");
        }

        @Override
        protected List<Receipt> doInBackground() {
            List<Long> ids = ctx.sales().findSaleIds(day);
            List<Receipt> receipts = new ArrayList<>();
            if (ids.isEmpty()) {
                publish(100);
                return receipts;
            }
            for (int i = 0; i < ids.size(); i++) {
                ctx.sales().findReceipt(ids.get(i)).ifPresent(receipts::add);
                publish((i + 1) * 100 / ids.size());
            }
            return receipts;
        }

        @Override
        protected void process(List<Integer> chunks) {
            int latest = chunks.get(chunks.size() - 1);
            progressBar.setValue(latest);
            statusLabel.setText("Loading report for " + day + "... " + latest + "%");
        }

        @Override
        protected void done() {
            try {
                List<Receipt> receipts = get();
                statusLabel.setText("Report ready: " + receipts.size() + " sales");
                showReport(day, receipts);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (ExecutionException e) {
                statusLabel.setText("Report failed");
                showError(e.getCause());
            }
        }
    }

    private void showReport(LocalDate day, List<Receipt> receipts) {
        DefaultTableModel m = new DefaultTableModel(
                new Object[]{"Receipt", "Time", "Cashier", "Method", "Items", "Total"}, 0) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        };
        BigDecimal total = BigDecimal.ZERO;
        BigDecimal cash = BigDecimal.ZERO;
        BigDecimal mpesa = BigDecimal.ZERO;
        DateTimeFormatter time = DateTimeFormatter.ofPattern("HH:mm:ss");
        for (Receipt r : receipts) {
            m.addRow(new Object[]{"#" + r.saleId(), r.time().format(time), r.cashierName(), r.method(),
                    r.itemCount(), Money.format(r.total())});
            total = total.add(r.total());
            if (r.method() == PaymentMethod.CASH) {
                cash = cash.add(r.total());
            } else {
                mpesa = mpesa.add(r.total());
            }
        }
        JDialog d = new JDialog(this, "Daily report - " + day, true);
        d.getContentPane().setLayout(new BorderLayout(8, 8));
        d.getContentPane().add(new JScrollPane(new JTable(m)), BorderLayout.CENTER);
        d.getContentPane().add(new JLabel("  " + receipts.size() + " sales   |   Total " + Money.format(total)
                + "   |   Cash " + Money.format(cash) + "   |   M-Pesa " + Money.format(mpesa) + "  "), BorderLayout.SOUTH);
        d.setSize(720, 380);
        d.setLocationRelativeTo(this);
        d.setVisible(true);
        progressBar.setValue(0);
    }

    // ------------------------------------------------------------------ rendering

    /** Formats prices as KES and paints rows with low stock in red. */
    private final class StockAwareRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable t, Object value, boolean selected,
                                                       boolean focus, int row, int column) {
            super.getTableCellRendererComponent(t, value, selected, focus, row, column);
            if (value instanceof BigDecimal price) {
                setText(Money.format(price));
                setHorizontalAlignment(RIGHT);
            } else if (value instanceof Integer) {
                setHorizontalAlignment(RIGHT);
            } else {
                setHorizontalAlignment(LEFT);
            }
            Product p = model.getAt(t.convertRowIndexToModel(row));
            if (selected) {
                setForeground(t.getSelectionForeground());
            } else {
                setForeground(p.isLowStock() ? Color.RED : t.getForeground());
            }
            return this;
        }
    }
}
