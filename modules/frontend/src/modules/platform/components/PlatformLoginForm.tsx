import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { Loader2 } from "lucide-react";
import { Button } from "@/modules/core/ui/button";
import { FormField, PasswordField } from "@/modules/core/ui/form-field";
import { applyServerFieldErrors, getApiProblem, getUserFriendlyError } from "@/modules/core/utils/apiError";
import { loginSchema, type LoginValues } from "@/modules/auth/schemas/auth";
import { usePlatformLogin } from "../hooks/usePlatformApi";

/**
 * Un solo mensaje para todo rechazo (spec platform-console, "Login de la consola"): no dice si falló el correo, la
 * clave, el rol o el bloqueo, para no ayudar a adivinar qué cuentas son de plataforma.
 */
const REJECTED = "Correo o contraseña incorrectos, o la cuenta está bloqueada por unos minutos.";

/** Correo y contraseña de la cuenta de plataforma. La redirección a la lista la hace la guarda al haber sesión. */
export function PlatformLoginForm() {
  const login = usePlatformLogin();
  const { register, handleSubmit, setError, formState: { errors } } = useForm<LoginValues>({
    resolver: zodResolver(loginSchema),
    mode: "onTouched",
    defaultValues: { email: "", password: "" },
  });

  const submit = (values: LoginValues) =>
    login.mutate(values, {
      onError: (error) => {
        if (getApiProblem(error)?.status === 401) setError("root", { type: "server", message: REJECTED });
        else if (!applyServerFieldErrors(error, setError)) {
          setError("root", { type: "server", message: getUserFriendlyError(error) });
        }
      },
    });

  return (
    <form onSubmit={handleSubmit(submit)} noValidate className="flex flex-col gap-4">
      <FormField
        label="Correo"
        name="email"
        type="email"
        inputMode="email"
        register={register}
        error={errors.email}
        required
      />
      <PasswordField
        label="Contraseña"
        name="password"
        autoComplete="current-password"
        register={register}
        error={errors.password}
        required
      />
      {errors.root ? (
        <p role="alert" className="text-sm text-destructive">
          {errors.root.message}
        </p>
      ) : null}
      <Button type="submit" size="lg" className="mt-2 w-full" disabled={login.isPending}>
        {login.isPending ? <Loader2 className="mr-2 size-4 animate-spin" /> : null}
        Entrar
      </Button>
    </form>
  );
}
