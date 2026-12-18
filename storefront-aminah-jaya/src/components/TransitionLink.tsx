import { A, AnchorProps, useIsRouting, useNavigate } from "@solidjs/router";
import { createEffect, createRoot, splitProps } from "solid-js";

export default function TransitionLink(props: AnchorProps) {
  const [local, others] = splitProps(props, ["onClick", "href"]);
  const navigate = useNavigate();
  const isRouting = useIsRouting();

  /** Selesai setelah halaman tujuan (berikut datanya) terpasang. */
  const routed = () =>
    new Promise<void>((resolve) =>
      createRoot((dispose) =>
        createEffect(() => {
          if (isRouting()) return;
          dispose();
          resolve();
        }),
      ),
    );

  const handleClick = (e: MouseEvent) => {
    if (typeof local.onClick === "function") {
      (local.onClick as any)(e as any);
    }

    if (e.defaultPrevented || e.button !== 0 || e.metaKey || e.altKey || e.ctrlKey || e.shiftKey) {
      return;
    }
    if (!document.startViewTransition || !local.href) return;

    e.preventDefault();
    document.startViewTransition(() => {
      navigate(local.href);
      return routed();
    });
  };

  return (
    <A href={local.href || ""} onClick={handleClick} {...others}>
      {props.children}
    </A>
  );
}
