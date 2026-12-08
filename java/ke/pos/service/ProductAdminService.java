package ke.pos.service;

import ke.pos.dao.ProductDao;
import ke.pos.model.Permission;
import ke.pos.model.Product;
import ke.pos.model.User;

import java.util.List;

/** Back-office product maintenance with role checks (SUPERVISOR may add/edit, only ADMIN may delete). */
public class ProductAdminService {
    private final ProductDao products;

    /** @param products DAO used for the actual database work */
    public ProductAdminService(ProductDao products) {
        this.products = products;
    }

    /**
     * Lists active products.
     *
     * @param user acting user (needs {@link Permission#VIEW_PRODUCTS})
     * @return all active products
     */
    public List<Product> list(User user) {
        Permissions.require(user, Permission.VIEW_PRODUCTS);
        return products.findAll();
    }

    /**
     * Adds a product.
     *
     * @param user acting user (needs {@link Permission#EDIT_PRODUCTS})
     * @param p    the new product
     * @return the saved product
     */
    public Product add(User user, Product p) {
        Permissions.require(user, Permission.EDIT_PRODUCTS);
        return products.insert(p);
    }

    /**
     * Updates a product.
     *
     * @param user acting user (needs {@link Permission#EDIT_PRODUCTS})
     * @param p    the product with its id
     */
    public void update(User user, Product p) {
        Permissions.require(user, Permission.EDIT_PRODUCTS);
        products.update(p);
    }

    /**
     * Deletes (or deactivates, if it has sales history) a product.
     *
     * @param user acting user (needs {@link Permission#DELETE_PRODUCTS})
     * @param id   product id
     * @return true if permanently deleted, false if deactivated
     */
    public boolean delete(User user, long id) {
        Permissions.require(user, Permission.DELETE_PRODUCTS);
        return products.delete(id);
    }
}
