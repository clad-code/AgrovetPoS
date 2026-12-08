package ke.pos.swing;

import ke.pos.model.Product;

import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.math.BigDecimal;

/** Modal add/edit form laid out with a GridBagLayout. */
final class ProductDialog extends JDialog {
    private final JTextField sku = new JTextField(20);
    private final JTextField name = new JTextField(20);
    private final JTextField category = new JTextField(20);
    private final JTextField price = new JTextField(20);
    private final JTextField stock = new JTextField(20);
    private final long id;
    private Product result;

    /**
     * Shows the dialog.
     *
     * @param existing product to edit, or null to add a new one
     * @return the validated product, or null if cancelled
     */
    static Product show(Window owner, Product existing) {
        ProductDialog d = new ProductDialog(owner, existing);
        d.setVisible(true);
        return d.result;
    }

    private ProductDialog(Window owner, Product existing) {
        super(owner, existing == null ? "Add product" : "Edit product", ModalityType.APPLICATION_MODAL);
        this.id = existing == null ? 0 : existing.id();
        if (existing != null) {
            sku.setText(existing.sku());
            name.setText(existing.name());
            category.setText(existing.category());
            price.setText(existing.price().toPlainString());
            stock.setText(String.valueOf(existing.stock()));
        }

        JPanel form = new JPanel(new GridBagLayout());
        addRow(form, 0, "SKU", sku);
        addRow(form, 1, "Name", name);
        addRow(form, 2, "Category", category);
        addRow(form, 3, "Price (KES)", price);
        addRow(form, 4, "Stock", stock);

        JButton ok = new JButton("Save");
        JButton cancel = new JButton("Cancel");
        ok.addActionListener(e -> onSave());
        cancel.addActionListener(e -> dispose());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.add(cancel);
        buttons.add(ok);

        getContentPane().setLayout(new BorderLayout());
        getContentPane().add(form, BorderLayout.CENTER);
        getContentPane().add(buttons, BorderLayout.SOUTH);
        getRootPane().setDefaultButton(ok);
        pack();
        setLocationRelativeTo(owner);
    }

    private static void addRow(JPanel form, int row, String label, JTextField field) {
        GridBagConstraints l = new GridBagConstraints();
        l.gridx = 0;
        l.gridy = row;
        l.anchor = GridBagConstraints.LINE_END;
        l.insets = new Insets(6, 10, 6, 6);
        form.add(new JLabel(label + ":"), l);

        GridBagConstraints f = new GridBagConstraints();
        f.gridx = 1;
        f.gridy = row;
        f.weightx = 1.0;
        f.fill = GridBagConstraints.HORIZONTAL;
        f.insets = new Insets(6, 0, 6, 10);
        form.add(field, f);
    }

    private void onSave() {
        try {
            String s = require(sku, "SKU");
            String n = require(name, "Name");
            String c = require(category, "Category");
            String priceText = price.getText().trim();
            if (!priceText.matches("\\d+(\\.\\d{1,2})?")) {
                throw new IllegalArgumentException("Price must be a number with at most 2 decimals.");
            }
            String stockText = stock.getText().trim();
            if (!stockText.matches("\\d{1,9}")) {
                throw new IllegalArgumentException("Stock must be a whole number (0 or more).");
            }
            result = new Product(id, s, n, c, new BigDecimal(priceText), Integer.parseInt(stockText));
            dispose();
        } catch (IllegalArgumentException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Check the form", JOptionPane.WARNING_MESSAGE);
        }
    }

    private static String require(JTextField f, String label) {
        String t = f.getText().trim();
        if (t.isEmpty()) {
            throw new IllegalArgumentException(label + " is required.");
        }
        return t;
    }
}
