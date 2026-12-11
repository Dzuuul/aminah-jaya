import { JSX, Show } from "solid-js";

/** Reusable card wrapper with a title header */
export function PageCard(props: {
  title: string;
  subtitle?: string;
  children: JSX.Element;
  action?: JSX.Element;
}) {
  return (
    <div class="tile">
      <div class="tile-head">
        <div>
          <h3 class="tile-title">{props.title}</h3>
          {props.subtitle && <p style={{ "font-size": "0.75rem", color: "var(--color-muted)", "margin-top": "0.125rem" }}>{props.subtitle}</p>}
        </div>
        {props.action && <div>{props.action}</div>}
      </div>
      <div>{props.children}</div>
    </div>
  );
}

/** A labelled info row — shows value as text, or slot when in edit mode */
export function InfoRow(props: {
  label: string;
  value: string;
  editing?: boolean;
  type?: string;
  onInput?: (val: string) => void;
  icon?: any;
}) {
  const Icon = props.icon;
  return (
    <div style={{ display: "flex", "align-items": "flex-start", gap: "1rem", padding: "0.75rem 0", "border-bottom": "1px solid var(--color-border)" }} class="last:border-0">
      {Icon && (
        <div style={{ width: "2rem", height: "2rem", "border-radius": "0.5rem", "background-color": "var(--color-sand)", display: "flex", "align-items": "center", "justify-content": "center", "flex-shrink": 0, "margin-top": "0.125rem" }}>
          <Icon size={15} style={{ color: "var(--color-muted)" }} />
        </div>
      )}
      <div style={{ flex: 1, "min-width": "0" }}>
        <p style={{ "font-size": "0.75rem", "font-weight": "700", color: "var(--color-muted)", "text-transform": "uppercase", "letter-spacing": "0.05em", "margin-bottom": "0.25rem" }}>{props.label}</p>
        <Show
          when={props.editing}
          fallback={<p style={{ "font-size": "0.875rem", "font-weight": "600", color: "var(--color-ink)", "word-break": "break-word" }}>{props.value}</p>}
        >
          <input
            type={props.type || "text"}
            value={props.value}
            onInput={(e) => props.onInput?.(e.currentTarget.value)}
            class="login-input"
          />
        </Show>
      </div>
    </div>
  );
}

/** Single activity timeline item */
export function ActivityItem(props: {
  action: string;
  detail: string;
  time: string;
}) {
  return (
    <div style={{ display: "flex", "align-items": "flex-start", gap: "1rem", padding: "0.75rem 0", "border-bottom": "1px solid var(--color-border)" }} class="last:border-0">
      <div style={{ display: "flex", "flex-direction": "column", "align-items": "center", gap: "0.25rem", "padding-top": "0.25rem" }}>
        <div style={{ width: "0.625rem", height: "0.625rem", "border-radius": "50%", "background-color": "var(--color-good-deep)", "flex-shrink": 0 }} />
      </div>
      <div style={{ flex: 1, "min-width": "0" }}>
        <p style={{ "font-size": "0.875rem", "font-weight": "600", color: "var(--color-ink)" }}>{props.action}</p>
        <p style={{ "font-size": "0.75rem", color: "var(--color-muted)", "margin-top": "0.125rem", overflow: "hidden", "text-overflow": "ellipsis", "white-space": "nowrap" }}>{props.detail}</p>
      </div>
      <span style={{ "font-size": "0.75rem", color: "var(--color-muted-light)", "white-space": "nowrap", "flex-shrink": 0, "margin-top": "0.125rem" }}>{props.time}</span>
    </div>
  );
}
