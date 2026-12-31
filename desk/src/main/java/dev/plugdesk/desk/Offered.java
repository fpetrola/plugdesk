package dev.plugdesk.desk;

import dev.crystal.plugins.api.Offer;
import dev.crystal.plugins.api.PluginArtifact;
import dev.plugdesk.app.Plugins;

import javax.swing.SwingWorker;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * What the plugins that are not here offer, each where the application says that kind of thing goes, and all of them
 * again under one menu. Choosing one brings its plugin and then does what was chosen. Asked of the catalogue away from
 * the window's thread: until it answers there is nothing.
 */
public final class Offered implements Actions {
  /** The roles that have a place, the first that the offering extension is deciding; and the menu that has them all, or null. */
  private final List<Class<?>> roles;
  private final String everything;
  private final Consumer<Offer> done;
  private final Supplier<Map<PluginArtifact, List<Offer>>> available;
  private final Consumer<String> bring;
  private Map<PluginArtifact, List<Offer>> known = Map.of();

  /** @param done what to do once the plugin is in: the thing that was chosen, which only the application knows how */
  public Offered(List<Class<?>> roles, String everything, Consumer<Offer> done) {
    this(roles, everything, done, () -> Plugins.areRead() ? Plugins.managing().availableOffering() : Map.of(), Plugins::add);
  }

  Offered(List<Class<?>> roles, String everything, Consumer<Offer> done,
          Supplier<Map<PluginArtifact, List<Offer>>> available, Consumer<String> bring) {
    this.roles = roles;
    this.everything = everything;
    this.done = done;
    this.available = available;
    this.bring = bring;
  }

  /**
   * Asks the catalogue again, and once it answers runs {@code arrived} on the window's thread: only when what it offers
   * changed, since what follows is usually making the menus again.
   */
  public void look(Runnable arrived) {
    new SwingWorker<Map<PluginArtifact, List<Offer>>, Void>() {
      protected Map<PluginArtifact, List<Offer>> doInBackground() {
        return available.get();
      }

      protected void done() {
        Map<PluginArtifact, List<Offer>> answered;
        try {
          answered = get();
        } catch (Exception cannotAsk) {
          return;
        }
        if (answered.equals(known)) return;
        known = answered;
        arrived.run();
      }
    }.execute();
  }

  /**
   * What that extension does now that it is here, said as it was while its plugin was not: in the same place, under
   * what it offers, or under that name when it offers nothing.
   */
  public Action here(Object extension, String name, Runnable doing) {
    return here(placeOf(roles.stream().filter(role -> role.isInstance(extension)).findFirst().orElseThrow()),
        extension, name, doing);
  }

  /** The same, in a place its offerer names: for what is not a role of a plugin, but something one brings. */
  public Action here(String place, Object extension, String name, Runnable doing) {
    dev.crystal.plugins.api.Offers offers = extension.getClass().getAnnotation(dev.crystal.plugins.api.Offers.class);
    return new Here(place + "/" + (offers == null ? Action.step(name) : offers.value()), extension, doing);
  }

  private record Here(String path, Object extension, Runnable doing) implements Action {
    public void run() {
      doing.run();
    }

    public Class<?> kind() {
      return extension.getClass();
    }
  }

  private static String placeOf(Class<?> role) {
    return role.getAnnotation(dev.plugdesk.app.Goes.class).value();
  }

  private static String said(String description) {
    return description == null || description.isEmpty() ? null : description;
  }

  /**
   * What the plugins that are here bring and none of {@code here} is: what works by itself, a button on a window, a
   * part of something else. Each said as its offer says it, under the shelf its offer names, for a catalogue.
   */
  public static List<Action> told(List<Action> here) {
    java.util.Set<String> said = here.stream().map(Action::offeredBy).collect(java.util.stream.Collectors.toSet());
    return Plugins.offering().stream()
        .filter(offer -> said(offer.description()) != null && !said.contains(offer.extension()))
        .<Action>map(offer -> new Told(offer, kindOf(offer))).toList();
  }

  /** The class of what made that offer, found through what plays one of its roles, as only its own plugin can load it. */
  private static Class<?> kindOf(Offer offer) {
    return offer.roles().stream().flatMap(Offered::playing)
        .filter(one -> one.getClass().getName().equals(offer.extension())).findFirst()
        .<Class<?>>map(Object::getClass).orElse(null);
  }

  private static java.util.stream.Stream<?> playing(String role) {
    try {
      return Plugins.found(Class.forName(role, false, Offered.class.getClassLoader())).stream();
    } catch (ClassNotFoundException | IllegalArgumentException notOneTheDeskSees) {
      return java.util.stream.Stream.empty();
    }
  }

  private record Told(Offer offer, Class<?> kind) implements Action {
    public String path() {
      return offer.text();
    }

    public void run() {
    }

    public boolean is(Class<?> role) {
      return offer.is(role);
    }

    public boolean opens() {
      return false;
    }

    public String description() {
      return offer.description();
    }

    public String known() {
      return said(offer.known());
    }

    public String symbol() {
      return said(offer.icon());
    }

    public String offeredBy() {
      return offer.extension();
    }

  }

  /** What the plugins not here would bring of that role, each under its own name: for a place of its own. */
  public List<Action> of(Class<?> role) {
    List<Action> holes = new ArrayList<>();
    known.forEach((artifact, offers) -> offers.stream().filter(offer -> offer.is(role) && !Plugins.isIn(artifact.id()))
        .forEach(offer -> holes.add(new Hole(offer.text(), artifact, offer))));
    return holes;
  }

  @Override
  public List<Action> actions() {
    List<Action> holes = new ArrayList<>();
    known.forEach((artifact, offers) -> offers.stream().filter(offer -> !Plugins.isIn(artifact.id())).forEach(offer -> {
      roles.stream().filter(offer::is).findFirst()
          .ifPresent(role -> holes.add(new Hole(placeOf(role) + "/" + offer.text(), artifact, offer)));
      if (everything != null) holes.add(new Hole(everything + "/" + offer.text(), artifact, offer));
    }));
    return holes;
  }

  private final class Hole implements Action {
    private final String path;
    private final PluginArtifact artifact;
    private final Offer offer;

    Hole(String path, PluginArtifact artifact, Offer offer) {
      this.path = path;
      this.artifact = artifact;
      this.offer = offer;
    }

    public String path() {
      return path;
    }

    public String needs() {
      return artifact.id();
    }

    /** What plays a role with a place in the menus opens there; anything else only comes. */
    public boolean opens() {
      return roles.stream().anyMatch(offer::is);
    }

    public String description() {
      return said(offer.description());
    }

    public String known() {
      return said(offer.known());
    }

    public String symbol() {
      return said(offer.icon());
    }

    public String picture() {
      String carried = Plugins.picturesIn(artifact.id()).get(offer.extension() + ".png");
      return carried != null ? carried : dev.plugdesk.app.Releases.pictureOf(artifact.id(), offer.extension());
    }

    public List<String> picturesOfTheRealOne() {
      Map<String, String> carried = Plugins.picturesIn(artifact.id());
      return java.util.stream.IntStream.iterate(1, i -> i + 1)
          .mapToObj(i -> carried.get(offer.extension() + ".real-" + i + ".jpg")).takeWhile(java.util.Objects::nonNull).toList();
    }

    public int place() {
      return 900;
    }

    public boolean is(Class<?> role) {
      return offer.is(role);
    }

    public String offeredBy() {
      return offer.extension();
    }

    public void run() {
      bringThen(() -> done.accept(offer));
    }

    public void bringThen(Runnable then) {
      new SwingWorker<Void, Void>() {
        protected Void doInBackground() {
          bring.accept(artifact.id());
          return null;
        }

        protected void done() {
          then.run();
        }
      }.execute();
    }
  }
}
