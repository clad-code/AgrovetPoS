package ke.pos.swing;

import ke.pos.model.Product;

import javax.swing.table.AbstractTableModel;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Table model backing the back-office product grid. */
final class ProductTableModel extends AbstractTableModel {
    private static final String[] COLUMNS = {"SKU", "Product", "Category", "Price", "Stock"};
    private List<Product> rows = new ArrayList<>();

    void setProducts(List<Product> products) {
        this.rows = new ArrayList<>(products);
        fireTableDataChanged();
    }

    Product getAt(int modelRow) {
        return rows.get(modelRow);
    }

    @Override public int getRowCount() { return rows.size(); }
    @Override public int getColumnCount() { return COLUMNS.length; }
    @Override public String getColumnName(int column) { return COLUMNS[column]; }

    @Override
    public Class<?> getColumnClass(int column) {
        return switch (column) {
            case 3 -> BigDecimal.class;
            case 4 -> Integer.class;
            default -> String.class;
        };
    }

    @Override
    public Object getValueAt(int row, int column) {
        Product p = rows.get(row);
        return switch (column) {
            case 0 -> p.sku();
            case 1 -> p.name();
            case 2 -> p.category();
            case 3 -> p.price();
            default -> p.stock();
        };
    }
}
