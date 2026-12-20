import { useState } from "react";
import Input from "./Input.jsx";
import Button from "./Button.jsx";
import { SPORTS } from "../utils/sports.js";

function validate(values) {
    if (values.title.trim() === "") {
        return "Donne un titre à ton événement.";
    }
    if (values.sport === "") {
        return "Choisis un sport.";
    }
    if (values.date === "") {
        return "Indique la date.";
    }
    if (values.time === "") {
        return "Indique l'heure.";
    }
    if (values.place.trim() === "") {
        return "Indique le lieu.";
    }
    if (
        values.maxParticipants === ""
        || Number(values.maxParticipants) < 2
        || Number.isInteger(Number(values.maxParticipants)) === false
    ) {
        return "Entre un nombre de participants d'au moins 2.";
    }
    if (new Date(values.date + "T" + values.time) < new Date()) {
        return "La date et l'heure doivent être dans le futur.";
    }
    return "";
}

function EventForm(props) {
    const [values, setValues] = useState(props.initialValues);
    const [validationError, setValidationError] = useState("");

    function change(event) {
        const { name, value } = event.target;
        setValues(current => ({ ...current, [name]: value }));
    }

    async function handleSubmit(event) {
        event.preventDefault();

        const error = validate(values);
        setValidationError(error);
        if (error !== "") {
            return;
        }

        await props.onSubmit(values);
    }

    return (
        <form className="form" onSubmit={handleSubmit} noValidate>
            <Input
                label="Titre"
                id="title"
                name="title"
                type="text"
                value={values.title}
                onChange={change}
                placeholder="Foot à 5 du vendredi"
            />

            <Input
                as="select"
                label="Sport"
                id="sport"
                name="sport"
                value={values.sport}
                onChange={change}
            >
                <option value="">Choisir un sport</option>
                {SPORTS.map(sportName => (
                    <option key={sportName} value={sportName}>
                        {sportName}
                    </option>
                ))}
            </Input>

            <div className="form__row">
                <Input
                    label="Date"
                    id="date"
                    name="date"
                    type="date"
                    value={values.date}
                    onChange={change}
                />
                <Input
                    label="Heure"
                    id="time"
                    name="time"
                    type="time"
                    value={values.time}
                    onChange={change}
                />
            </div>

            <Input
                label="Lieu"
                id="place"
                name="place"
                type="text"
                value={values.place}
                onChange={change}
                placeholder="Complexe du Lac 2, Tunis"
            />

            <Input
                label="Nombre maximum de participants"
                id="maxParticipants"
                name="maxParticipants"
                type="number"
                value={values.maxParticipants}
                onChange={change}
                hint="Les inscriptions se ferment quand ce nombre est atteint."
            />

            {(validationError !== "" || (props.error || "") !== "") && (
                <p className="field__error" role="alert">
                    {validationError || props.error}
                </p>
            )}

            <div className="form__actions">
                <Button
                    type="submit"
                    disabled={props.loading || props.disabled}
                >
                    {props.loading ? props.loadingLabel : props.submitLabel}
                </Button>
                {props.children}
            </div>
        </form>
    );
}

export default EventForm;
