package gtnhqol.ae2qol.jei;

import gtnhqol.ae2qol.client.ae2.Transfer;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.LinkedHashSet;
import java.util.Set;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.transfer.IRecipeTransferContext;
import mezz.jei.api.registration.IRecipeTransferRegistration;

/**
 * Wraps the handlers AE2 registers for its terminals. Proxies, because the handler interfaces and the ways of calling
 * them differ between viewer versions, and whatever we do not take over must reach AE2's object unchanged.
 */
public final class TransferProxies {

    private TransferProxies() {
    }

    public static IRecipeTransferRegistration wrap(IRecipeTransferRegistration registration) {
        return (IRecipeTransferRegistration) proxy(registration, (self, method, args) -> {
            String name = method.getName();
            if ((name.equals("addRecipeTransferHandler") || name.equals("addUniversalRecipeTransferHandler"))
                    && args != null && isHandler(args[0])) {
                args = args.clone();
                args[0] = handler(args[0]);
            }
            return invoke(registration, method, args);
        });
    }

    private static boolean isHandler(Object object) {
        return interfaces(object).stream()
                .anyMatch(type -> type.getName().startsWith("mezz.jei.api.recipe.transfer."));
    }

    private static Object handler(Object original) {
        return proxy(original, (self, method, args) -> {
            if (method.getName().equals("equals") && args != null && args[0] == self) return true;
            if (!method.getName().equals("transferRecipe") || args == null) return invoke(original, method, args);
            Object[] call = args;
            if (args.length == 6) {
                return Transfer.transfer(args[0], args[1], (IRecipeSlotsView) args[2], (Boolean) args[5],
                        () -> quietly(original, method, call));
            }
            if (args.length == 2 && args[0] instanceof IRecipeTransferContext<?, ?> context) {
                return Transfer.transfer(context.getContainer(), context.getRecipe(), context.getRecipeSlots(),
                        (Boolean) args[1], () -> quietly(original, method, call));
            }
            return invoke(original, method, args);
        });
    }

    private static Object proxy(Object original, InvocationHandler calls) {
        Set<Class<?>> interfaces = interfaces(original);
        return Proxy.newProxyInstance(IRecipeTransferRegistration.class.getClassLoader(),
                interfaces.toArray(Class<?>[]::new), calls);
    }

    /** The viewer's interfaces the object implements, through its superclasses too. */
    private static Set<Class<?>> interfaces(Object object) {
        Set<Class<?>> found = new LinkedHashSet<>();
        for (Class<?> type = object.getClass(); type != null; type = type.getSuperclass()) {
            for (Class<?> one : type.getInterfaces()) {
                if (one.getName().startsWith("mezz.jei.")) found.add(one);
            }
        }
        return found;
    }

    private static Object quietly(Object target, Method method, Object[] args) {
        try {
            return invoke(target, method, args);
        } catch (Throwable e) {
            throw TransferProxies.<RuntimeException>rethrow(e);
        }
    }

    private static Object invoke(Object target, Method method, Object[] args) throws Throwable {
        try {
            return method.invoke(target, args);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> T rethrow(Throwable e) throws T {
        throw (T) e;
    }
}
